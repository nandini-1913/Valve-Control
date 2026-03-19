package com.example.android.bluetoothlegatt;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.text.method.ScrollingMovementMethod;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.NumberPicker;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.view.GestureDetectorCompat;

import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public class DeviceControlActivity extends Activity implements CompoundButton.OnCheckedChangeListener {

    byte plaintext[] = new byte[72];
    byte key[] = {0x61, 0x21, 0x31, 0x41, 0x51, 0x61, 0x71, (byte) 0x81, 0x12, 0x22, 0x32, 0x42, 0x52, 0x62, 0x72, (byte) 0x82};

    byte[] data_after_encrypt = new byte[48];

    private final static String TAG = DeviceControlActivity.class.getSimpleName();

    byte  valve_flag = 0;
    private ImageButton scanBtn;
    private boolean isConfigured = false;

    private Switch valve_flag_input;

    public static final String EXTRAS_DEVICE_NAME = "DEVICE_NAME";
    public static final String EXTRAS_DEVICE_ADDRESS = "DEVICE_ADDRESS";
    public String mDeviceName;
    private TextView mConnectionState;
    private String mDeviceAddress;

    private BluetoothLeService mBluetoothLeService;
    private ArrayList<ArrayList<BluetoothGattCharacteristic>> mGattCharacteristics =
            new ArrayList<ArrayList<BluetoothGattCharacteristic>>();
    private boolean mConnected = false;
    private static final String PREFS_NAME = "MyPrefs";

    private BluetoothGattCharacteristic mNotifyCharacteristic;
    private BluetoothGattCharacteristic mwriteCharacteristic;

    private final String LIST_NAME = "NAME";
    private final String LIST_UUID = "UUID";

    // Code to manage Service lifecycle.
    private final ServiceConnection mServiceConnection = new ServiceConnection() {

        @Override
        public void onServiceConnected(ComponentName componentName, IBinder service) {
            mBluetoothLeService = ((BluetoothLeService.LocalBinder) service).getService();
            if (!mBluetoothLeService.initialize()) {
                Log.e(TAG, "Unable to initialize Bluetooth");
                Toast.makeText(getApplicationContext(), "Unable to initialize Bluetooth", Toast.LENGTH_SHORT).show();
                finish();
            }
            // Automatically connects to the device upon successful start-up initialization.

            mBluetoothLeService.connect(mDeviceAddress);

        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            mBluetoothLeService = null;
        }
    };


    private final BroadcastReceiver mGattUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            final String action = intent.getAction();

            if (BluetoothLeService.ACTION_GATT_CONNECTED.equals(action)) {
                mConnected = true;
                updateConnectionState(R.string.connected);
                invalidateOptionsMenu();

            } else if (BluetoothLeService.ACTION_GATT_DISCONNECTED.equals(action)) {
                mConnected = false;
                updateConnectionState(R.string.disconnected);
                invalidateOptionsMenu();

            } else if (BluetoothLeService.ACTION_GATT_SERVICES_DISCOVERED.equals(action)) {

                displayGattServices(mBluetoothLeService.getSupportedGattServices());

                // ✅ SAFE CHECK ADDED
                if (mGattCharacteristics != null && mGattCharacteristics.size() > 0) {

                    try {
                        // ⚠️ Check index safely before accessing
                        if (mGattCharacteristics.size() > 3 &&
                                mGattCharacteristics.get(3) != null &&
                                mGattCharacteristics.get(3).size() > 0) {

                            final BluetoothGattCharacteristic characteristic =
                                    mGattCharacteristics.get(3).get(0);

                            final int charaProp = characteristic.getProperties();

                            // ✅ NOTIFY
                            if ((charaProp & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                                mBluetoothLeService.setCharacteristicNotification(characteristic, true);

                                BluetoothGattDescriptor descriptor = characteristic.getDescriptor(
                                        UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"));

                                if (descriptor != null) {
                                    descriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                                    mBluetoothLeService.writeDescriptor(descriptor);
                                } else {
                                    Log.e(TAG, "Descriptor is null");
                                }
                            }

                            // ✅ WRITE
                            if ((charaProp & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                                    (charaProp & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {

                                mwriteCharacteristic = characteristic;
                                Log.d(TAG, "Write characteristic set successfully");
                            } else {
                                Log.e(TAG, "Characteristic does not support WRITE");
                            }

                        } else {
                            Log.e(TAG, "Required characteristic not found (index issue)");
                            Toast.makeText(context, "BLE characteristic not found", Toast.LENGTH_SHORT).show();
                        }

                    } catch (Exception e) {
                        e.printStackTrace();
                        Log.e(TAG, "Error while accessing characteristic: " + e.getMessage());
                        Toast.makeText(context, "Error setting BLE characteristic", Toast.LENGTH_SHORT).show();
                    }
                }

            } else if (BluetoothLeService.ACTION_DATA_AVAILABLE.equals(action)) {

                String data = intent.getStringExtra(BluetoothLeService.EXTRA_DATA);

//                if (data != null && !data.isEmpty()) {
//                    if (logTv != null) {
//                        logTv.append("Res: " + data + "\n");
//                    } else {
//                        Log.e(TAG, "logTv is NULL");
//                    }
//                }
            }
        }
    };


    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.gatt_services_characteristics);

        valve_flag_input = (Switch) findViewById(R.id.valve_switch);

        valve_flag = 1;

        valve_flag_input.setChecked(true);


        valve_flag_input.setOnCheckedChangeListener(this);

        final Intent intent = getIntent();
        mDeviceName = intent.getStringExtra(EXTRAS_DEVICE_NAME);
        mDeviceAddress = intent.getStringExtra(EXTRAS_DEVICE_ADDRESS);
        ((TextView) findViewById(R.id.device_address)).setText(mDeviceAddress);
        mConnectionState = (TextView) findViewById(R.id.connection_state);


        getActionBar().setTitle(mDeviceName);
        getActionBar().setDisplayHomeAsUpEnabled(true);

        Intent gattServiceIntent = new Intent(this, BluetoothLeService.class);
        bindService(gattServiceIntent, mServiceConnection, BIND_AUTO_CREATE);



//        scanBtn = findViewById(R.id.scanBtn);
//
//        if (scanBtn != null) {
//            scanBtn.setOnClickListener(v -> {
//                IntentIntegrator intentIntegrator = new IntentIntegrator(DeviceControlActivity.this);
//                intentIntegrator.setPrompt("Scan a barcode or QR Code");
//                intentIntegrator.setOrientationLocked(false);
//                intentIntegrator.initiateScan();
//            });
//        }

    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return super.onTouchEvent(event);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        IntentResult intentResult = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
        if (intentResult != null) {
            if (intentResult.getContents() == null) {
                Toast.makeText(getBaseContext(), "Cancelled", Toast.LENGTH_SHORT).show();
            } else {
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(mGattUpdateReceiver, makeGattUpdateIntentFilter(), Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(mGattUpdateReceiver, makeGattUpdateIntentFilter());
        }
        if (mBluetoothLeService != null) {
            final boolean result = mBluetoothLeService.connect(mDeviceAddress);
            Log.d(TAG, "Connect request result=" + result);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(mGattUpdateReceiver);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unbindService(mServiceConnection);
        mBluetoothLeService = null;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.gatt_services, menu);
        if (mConnected) {
            menu.findItem(R.id.menu_connect).setVisible(false);
            menu.findItem(R.id.menu_disconnect).setVisible(true);
        } else {
            menu.findItem(R.id.menu_connect).setVisible(true);
            menu.findItem(R.id.menu_disconnect).setVisible(false);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.menu_connect:
                mBluetoothLeService.connect(mDeviceAddress);

                return true;
            case R.id.menu_disconnect:
                mBluetoothLeService.disconnect();
                return true;
            case android.R.id.home:
                onBackPressed();
                return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void updateConnectionState(final int resourceId) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                mConnectionState.setText(resourceId);
            }
        });
    }

    private void displayGattServices(List<BluetoothGattService> gattServices) {
        if (gattServices == null) return;
        String uuid = null;
        String unknownServiceString = getResources().getString(R.string.unknown_service);
        String unknownCharaString = getResources().getString(R.string.unknown_characteristic);
        ArrayList<HashMap<String, String>> gattServiceData = new ArrayList<HashMap<String, String>>();
        ArrayList<ArrayList<HashMap<String, String>>> gattCharacteristicData
                = new ArrayList<ArrayList<HashMap<String, String>>>();
        mGattCharacteristics = new ArrayList<ArrayList<BluetoothGattCharacteristic>>();

        // Loops through available GATT Services.
        for (BluetoothGattService gattService : gattServices) {
            HashMap<String, String> currentServiceData = new HashMap<String, String>();
            uuid = gattService.getUuid().toString();
            gattServiceData.add(currentServiceData);

            ArrayList<HashMap<String, String>> gattCharacteristicGroupData =
                    new ArrayList<HashMap<String, String>>();
            List<BluetoothGattCharacteristic> gattCharacteristics =
                    gattService.getCharacteristics();
            ArrayList<BluetoothGattCharacteristic> charas =
                    new ArrayList<BluetoothGattCharacteristic>();

            // Loops through available Characteristics.
            for (BluetoothGattCharacteristic gattCharacteristic : gattCharacteristics) {
                charas.add(gattCharacteristic);
                HashMap<String, String> currentCharaData = new HashMap<String, String>();
                uuid = gattCharacteristic.getUuid().toString();
                gattCharacteristicGroupData.add(currentCharaData);
            }
            mGattCharacteristics.add(charas);
            gattCharacteristicData.add(gattCharacteristicGroupData);
        }
    }


    public void valve_op(View view) throws Exception {

        boolean isValveOn = valve_flag_input.isChecked();
        valve_flag = isValveOn ? (byte) 0x01 : (byte) 0x00;  //  0x00 for open, 0x01 for closed

        Log.d(TAG, "Valve flag set to: " + valve_flag);

        // Prepare the data for encryption
        byte[] data_encrypt = new byte[2];
        data_encrypt[0] = (byte) 0x01;
        data_encrypt[1] = valve_flag;

        Log.d(TAG, "Data to encrypt: " + Arrays.toString(data_encrypt));

        byte[] data_after_encrypt = encrypt(data_encrypt, key);
        Log.d(TAG, "Encrypted data: " + Arrays.toString(data_after_encrypt));

        // Prepare the base plaintext
        byte[] base_plaintext = {0x55, 0x13, 0x1C, 0x10};

        // Combine the base plaintext with the encrypted data
        byte[] newPlaintext = new byte[base_plaintext.length + data_after_encrypt.length];
        System.arraycopy(base_plaintext, 0, newPlaintext, 0, base_plaintext.length);
        System.arraycopy(data_after_encrypt, 0, newPlaintext, base_plaintext.length, data_after_encrypt.length);

        // Add a checksum or other terminating byte if needed (e.g., 0xAA)
        byte[] finalPlaintext = new byte[newPlaintext.length + 1];
        System.arraycopy(newPlaintext, 0, finalPlaintext, 0, newPlaintext.length);
        finalPlaintext[finalPlaintext.length - 1] = (byte) 0xAA;  // 0xAA as end byte

        Log.d(TAG, "Final plaintext to send: " + Arrays.toString(finalPlaintext));

        // Finalize the plaintext for transmission
        plaintext = finalPlaintext;

        // Print the final encrypted plaintext and send it
        encrypt_print(plaintext);
        if (mwriteCharacteristic == null) {
            Toast.makeText(this, "BLE not ready", Toast.LENGTH_SHORT).show();
            return;
        }
        mwriteCharacteristic.setValue(plaintext);
        // Send the data via Bluetooth
        boolean success = mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
        Log.d(TAG, "Bluetooth write status: " + success);
    }

    static IntentFilter makeGattUpdateIntentFilter() {
        final IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        intentFilter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        intentFilter.addAction(BluetoothLeService.ACTION_GATT_CONNECTED);
        intentFilter.addAction(BluetoothLeService.ACTION_GATT_DISCONNECTED);
        intentFilter.addAction(BluetoothLeService.ACTION_GATT_SERVICES_DISCOVERED);
        intentFilter.addAction(BluetoothLeService.ACTION_DATA_AVAILABLE);
        return intentFilter;
    }

    // ONLY showing modified parts (rest remains EXACT SAME)

    @Override
    public void onCheckedChanged(CompoundButton compoundButton, boolean isChecked) {

        switch (compoundButton.getId()) {

            case R.id.valve_switch:
                if (isChecked)
                    valve_flag = 1;
                else
                    valve_flag = 0;
                break;

            default:
                throw new IllegalStateException("Unexpected value: " + compoundButton.getId());
        }
    }


    private void show_message(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    public static byte[] encrypt(byte[] data, byte[] key) throws Exception {
        SecretKeySpec secretKeySpec = new SecretKeySpec(key, "AES");
        Cipher cipher = Cipher.getInstance("AES/ECB/PKCS7Padding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec);
        return cipher.doFinal(data);
    }

    private void encrypt_print(byte[] data_enc) {
        StringBuilder stringBuilder = new StringBuilder();
        for (byte b : data_enc) {
            stringBuilder.append(String.format("%02X ", b));
        }
        Log.d(TAG, "ENCRYPTED VALUE: " + stringBuilder.toString().trim());
    }

    public void debug_win(View view) throws Exception {
        Intent debugIntent = new Intent(this, DebugWindow.class);
        mBluetoothLeService.disconnect();
        debugIntent.putExtra("device_address", mDeviceAddress);
        debugIntent.putExtra("device_name", mDeviceName);
        startActivity(debugIntent);
    }

}