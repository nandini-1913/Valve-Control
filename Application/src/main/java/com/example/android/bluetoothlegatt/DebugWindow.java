package com.example.android.bluetoothlegatt;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.text.InputType;
import android.text.method.ScrollingMovementMethod;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.Date;
import java.text.SimpleDateFormat;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public class DebugWindow extends AppCompatActivity implements CompoundButton.OnCheckedChangeListener {

    private Workbook workbook;
    private SimpleDateFormat dateFormat;
    private String currentDeviceName;
    private static final int PERMISSION_REQUEST_CODE = 100;
    Button exit_btn, send_cmd_btn;
    EditText editText;

    File filePath;

    private  ImageButton download;
    private  TextView debug_logtv;
    private  Button save_btn, save_event, DB_erase;
    private static final int REQUEST_EXTERNAL_STORAGE = 1;
    private int dayCounter = 1;

    private ImageButton Clear, Copy;
    private Switch nb_en_input;
    byte nb_en_flag = 0;
    private final static String TAG = DebugWindow.class.getSimpleName();
    private BluetoothGattCharacteristic mwriteCharacteristic;
    private BluetoothLeService mBluetoothLeService;
    //int connection_state = 0;
    private String mDeviceAddress;
    public String mDeviceName;
    private TextView mConnectionState;
    byte[] data_after_encrypt = new byte[48];

    private boolean mConnected = false;
    private ArrayList<ArrayList<BluetoothGattCharacteristic>> mGattCharacteristics =
            new ArrayList<ArrayList<BluetoothGattCharacteristic>>();
    byte key[] = {0x61, 0x21, 0x31, 0x41, 0x51, 0x61, 0x71, (byte) 0x81, 0x12, 0x22, 0x32, 0x42, 0x52, 0x62, 0x72, (byte) 0x82};

    byte plaintext[] = new byte[72];

    LinkedHashMap<String, ArrayList<String>> hourlyDataMap = new LinkedHashMap<>();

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
            Log.d(TAG, "Initialized Bluetooth");
            mBluetoothLeService.disconnect();
            mBluetoothLeService.connect(mDeviceAddress);
            Log.e(TAG, "DEVICE ADDRESS" + mDeviceAddress);
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            mBluetoothLeService = null;
            Log.d(TAG, "Initialized Bluetooth failed");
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
                Log.d("DebugWindow", "✅ GATT Connected");

            } else if (BluetoothLeService.ACTION_GATT_DISCONNECTED.equals(action)) {
                mConnected = false;
                updateConnectionState(R.string.disconnected);
                invalidateOptionsMenu();
                mwriteCharacteristic = null; // Reset to avoid using stale reference
                Log.w("DebugWindow", "⚠️ GATT Disconnected");

            } else if (BluetoothLeService.ACTION_GATT_SERVICES_DISCOVERED.equals(action)) {
                // Services discovered
                List<BluetoothGattService> services = mBluetoothLeService.getSupportedGattServices();
                if (services == null) {
                    Log.e("DebugWindow", "❌ No GATT services found!");
                    return;
                }

                // Display services for debugging (optional)
                displayGattServices(services);

                mwriteCharacteristic = null; // Reset before finding
                BluetoothGattCharacteristic notifyCharacteristic = null;

                // Loop through all services and characteristics
                for (BluetoothGattService service : services) {
                    Log.d("DebugWindow", "Service: " + service.getUuid());
                    for (BluetoothGattCharacteristic characteristic : service.getCharacteristics()) {
                        int props = characteristic.getProperties();
                        Log.d("DebugWindow", "  ↳ Characteristic: " + characteristic.getUuid() + " | props=" + props);

                        // Identify WRITE or WRITE_NO_RESPONSE characteristic
                        if ((props & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                                (props & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                            mwriteCharacteristic = characteristic;
                            Log.d("DebugWindow", "✅ Writable characteristic found: " + characteristic.getUuid());
                        }

                        // Identify NOTIFY characteristic
                        if ((props & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                            notifyCharacteristic = characteristic;
                            Log.d("DebugWindow", "🔔 Notify characteristic found: " + characteristic.getUuid());
                        }
                    }
                }

                // Enable notifications if available
                if (notifyCharacteristic != null) {
                    mBluetoothLeService.setCharacteristicNotification(notifyCharacteristic, true);

                    BluetoothGattDescriptor descriptor = notifyCharacteristic.getDescriptor(
                            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"));
                    if (descriptor != null) {
                        descriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                        mBluetoothLeService.writeDescriptor(descriptor);
                        Log.d("DebugWindow", "✅ Notifications enabled");
                    } else {
                        Log.w("DebugWindow", "⚠️ No CCC descriptor found for notify characteristic");
                    }
                } else {
                    Log.w("DebugWindow", "⚠️ No notify characteristic found");
                }

                if (mwriteCharacteristic == null) {
                    Log.e("DebugWindow", "❌ No writable characteristic found — buttons will be disabled");
                    Toast.makeText(context, "No writable characteristic found. Try reconnecting.", Toast.LENGTH_SHORT).show();
                }

            } else if (BluetoothLeService.ACTION_DATA_AVAILABLE.equals(action)) {
                String data = intent.getStringExtra(BluetoothLeService.EXTRA_DATA);
                if (data != null) {
                    debug_logtv.append("Res: " + data + "\n");
                    Log.d("DebugWindow", "📥 Received Data: " + data);

                    // processHourlyLog("Res: " + data);
                    processHourlyLog(data);

                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.debug_window);
        Intent intent = getIntent();
        if (intent != null && intent.hasExtra("device_address")) {
            mDeviceAddress = intent.getStringExtra("device_address");
        }
        if (intent != null && intent.hasExtra("device_name")) {
            mDeviceName = intent.getStringExtra("device_name");
        }

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(mDeviceName);
        } else {
            Log.e(TAG, "ActionBar is not available");
        }

        Intent gattServiceIntent = new Intent(this, BluetoothLeService.class);
        bindService(gattServiceIntent, mServiceConnection, BIND_AUTO_CREATE);
        ((TextView) findViewById(R.id.device_address)).setText(mDeviceAddress);
        send_cmd_btn = (Button) findViewById(R.id.debug_write_btn);
        debug_logtv = (TextView) findViewById(R.id.debug_logcat);
        save_btn = (Button) findViewById(R.id.daily_log);
        save_event = (Button) findViewById(R.id.tamper_log);
        DB_erase = (Button) findViewById(R.id.database_reset_btn);
        Clear = (ImageButton) findViewById(R.id.clear_btn);
        Copy = (ImageButton) findViewById(R.id.copy_btn);
        nb_en_input = (Switch) findViewById(R.id.nb_switch);
        editText = findViewById(R.id.at_com);
        Spinner spinner = findViewById(R.id.spinner);
        nb_en_flag = 0;
        nb_en_input.setChecked(false);
        nb_en_input.setOnCheckedChangeListener(this);

        //save and export data in excel
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            // Permission is not granted, request it
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, PERMISSION_REQUEST_CODE);
        }

        save_btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {

                exportToExcel(debug_logtv.getText().toString());
            }
        });

        save_event.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exportEventExcel(debug_logtv.getText().toString());

            }
        });


        //clear $ copy code in log window
        Clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                debug_logtv.setText("");
                Toast.makeText(DebugWindow.this, "clear", Toast.LENGTH_SHORT).show();
            }
        });

        Copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("copy", debug_logtv.getText().toString());
                clipboard
                        .setPrimaryClip(clip);
                Toast.makeText(DebugWindow.this, "copied", Toast.LENGTH_SHORT).show();
            }
        });

        mConnectionState = (TextView) findViewById(R.id.connection_state);
        debug_logtv.setMovementMethod(new ScrollingMovementMethod());
        debug_logtv.append("WELCOME TO RIO DEBUG SCREEN");

//DROP DOWN LIST FOR AT COMMANDS SEQUENCE............
        String[] options = {"ATE0", " AT+CPIN?", "AT+CSQ" ," AT+CEREG?" , " AT+COPS?" ,"AT+IVSN","AT+CGMR", "AT+CGDCONT?"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        spinner.setAdapter(adapter);

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parentView, View selectedItemView, int position, long id) {
                // Perform action based on selected item
                String selectedOption = options[position];

                editText.setText(selectedOption);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parentView) {
                // Do nothing
            }
        });

    }

    private void exportToExcel(String data) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        Workbook workbook = null;
        Sheet sheet = null;

        try {
            // Generate file name
            String fileName = mDeviceName.replaceAll("[^a-zA-Z0-9-_\\.]", "_") + "_daily_log.xls";

            // ✅ Save file in public Downloads directory
            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!downloadsDir.exists()) downloadsDir.mkdirs();

            File file = new File(downloadsDir, fileName);

            workbook = new HSSFWorkbook();  // Using .xls (fully Android compatible)
            sheet = workbook.createSheet("Data");

            // Header row
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Sr No.");
            headerRow.createCell(1).setCellValue("Days");
            headerRow.createCell(2).setCellValue("Meter sr. no.");
            headerRow.createCell(3).setCellValue("Meter Type");
            headerRow.createCell(4).setCellValue("Meter mfg.");
            headerRow.createCell(5).setCellValue("Encrypted Data");
            headerRow.createCell(6).setCellValue("Retrieving Time stamp");

            int nextRowNum = 1;
            String[] lines = data.split("\n");

            for (String line : lines) {
                int dataIndex = line.indexOf("EEPROM DATA:");
                while (dataIndex != -1) {
                    Row row = sheet.createRow(nextRowNum);
                    row.createCell(0).setCellValue(nextRowNum);
                    row.createCell(1).setCellValue(nextRowNum);
                    row.createCell(2).setCellValue(mDeviceName);
                    row.createCell(3).setCellValue("NBIoT");
                    row.createCell(4).setCellValue("CIPL");
                    String encryptedData = extractEncryptedData(line.substring(dataIndex));
                    row.createCell(5).setCellValue(encryptedData);
                    row.createCell(6).setCellValue(dateFormat.format(new Date()));
                    dataIndex = line.indexOf("EEPROM DATA:", dataIndex + 1);
                    nextRowNum++;
                }
            }

            FileOutputStream fileOut = new FileOutputStream(file);
            workbook.write(fileOut);
            fileOut.close();

            Toast.makeText(this, "✅ Excel saved to Downloads: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();
            Log.d("DebugWindow", "Excel exported to: " + file.getAbsolutePath());

        } catch (IOException e) {
            Log.e("DebugWindow", "Error exporting Excel: " + e.getMessage());
            Toast.makeText(this, "❌ Error exporting Excel: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        } finally {
            if (workbook != null) {
                try {
                    workbook.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    // Helper method to clear the contents of a sheet
    private void clearSheet(Sheet sheet) {
        int lastRowNum = sheet.getLastRowNum();

        for (int i = lastRowNum; i >= 1; i--) { // Start from 1 to preserve headers
            sheet.removeRow(sheet.getRow(i));
        }
    }

    // Helper method to extract 16 bytes of data after the colon (:)
    private String extractEncryptedData(String line) {
        String result = "";

        // Find the index of "EEPROM DATA:"
        int dataIndex = line.indexOf("EEPROM DATA:");
        if (dataIndex != -1) {
            // Move index to the start of data after "EEPROM DATA:"
            dataIndex += "EEPROM DATA:".length();

            // Extract substring from dataIndex to dataIndex + 16 characters or end of line
            if (dataIndex + 32 <= line.length()) {
                result = line.substring(dataIndex, dataIndex + 32);
            } else {
                result = line.substring(dataIndex); // If less than 16 characters remaining
            }
        }
        return result.trim(); // Trim any trailing whitespace
    }



    //EXPORT TAMPER EVENT INTO EXCEL SHEET
    private void exportEventExcel(String data) {
        Workbook workbook = null;
        Sheet sheet = null;
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

        try {
            // Generate a unique file name based on mDeviceName and timestamp
            String fileName = mDeviceName.replaceAll("[^a-zA-Z0-9-_\\.]", "_") + "_event_log.xls";
            // Use a consistent file name
            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!downloadsDir.exists()) downloadsDir.mkdirs();

            File file = new File(downloadsDir, fileName);

            workbook = new HSSFWorkbook();  // Using .xls (fully Android compatible)
            sheet = workbook.createSheet("Data");

            // Header row
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Sr No.");
            headerRow.createCell(1).setCellValue("No. of Events");
            headerRow.createCell(2).setCellValue("Meter sr. no.");
            headerRow.createCell(3).setCellValue("Meter Type");
            headerRow.createCell(4).setCellValue("Meter mfg.");
            headerRow.createCell(5).setCellValue("Encrypted Data");
            headerRow.createCell(6).setCellValue("Retrieving Time stamp");

            int nextRowNum = 1;
            String[] lines = data.split("\n");


            for (String line : lines) {
                int dataIndex = line.indexOf("TAMPER DATA:");
                while (dataIndex != -1) {
                    Row row = sheet.createRow(nextRowNum);
                    row.createCell(0).setCellValue(nextRowNum);
                    row.createCell(1).setCellValue(nextRowNum);
                    row.createCell(2).setCellValue(mDeviceName);
                    row.createCell(3).setCellValue("NBIoT");
                    row.createCell(4).setCellValue("CIPL");
                    String encryptedData = extractEncryptedTamperData(line.substring(dataIndex));
                    row.createCell(5).setCellValue(encryptedData);
                    row.createCell(6).setCellValue(dateFormat.format(new Date()));
                    dataIndex = line.indexOf("TAMPER DATA:", dataIndex + 1);
                    nextRowNum++;
                }
            }

            FileOutputStream fileOut = new FileOutputStream(file);
            workbook.write(fileOut);
            fileOut.close();

            Toast.makeText(this, "✅ Excel saved to Downloads: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();
            Log.d("DebugWindow", "Excel exported to: " + file.getAbsolutePath());

        } catch (IOException e) {
            Log.e("DebugWindow", "Error exporting Excel: " + e.getMessage());
            Toast.makeText(this, "❌ Error exporting Excel: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        } finally {
            if (workbook != null) {
                try {
                    workbook.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    // Helper method to extract 16 bytes of data after the colon (:)
    private String extractEncryptedTamperData(String line) {
        String result = "";

        // Find the index of "EEPROM DATA:"
        int dataIndex = line.indexOf("TAMPER DATA:");
        if (dataIndex != -1) {
            // Move index to the start of data after "EEPROM DATA:"
            dataIndex += "TAMPER DATA:".length();

            // Extract substring from dataIndex to dataIndex + 16 characters or end of line
            if (dataIndex + 32 <= line.length()) {
                result = line.substring(dataIndex, dataIndex + 32);
            } else {
                result = line.substring(dataIndex); // If less than 16 characters remaining
            }
        }

        return result.trim(); // Trim any trailing whitespace
    }

    public void processHourlyLog(String logLine) {

        logLine = logLine.trim();

        // ---------- Detect & Create New Day ----------
        if (logLine.contains("DAY")) {
            String dayNum = logLine.replaceAll("[^0-9]", "");
            String dayKey = "DAY " + dayNum;

            if (!hourlyDataMap.containsKey(dayKey))
                hourlyDataMap.put(dayKey, new ArrayList<>());

            // Extract data after ":" if present
            if (logLine.contains(":")) {
                String hexData = logLine.substring(logLine.indexOf(":") + 1).replace(" ", "").trim();

                // Store only if it looks like valid hex
                if (hexData.matches("^[0-9A-Fa-f]+$")) {
                    hourlyDataMap.get(dayKey).add(trimTo176Bytes(hexData));
                }
            }

            return;
        }

        // ---------- Store Data Lines (Received Data / Random Hex) ----------
        if (logLine.contains(":")) {
            logLine = logLine.substring(logLine.indexOf(":") + 1).trim();
        }

        // Validate hex
        String cleanData = logLine.replace(" ", "").trim();

        if (cleanData.matches("^[0-9A-Fa-f]+$")) {

            String lastKey = null;
            for (String key : hourlyDataMap.keySet()) lastKey = key;

            if (lastKey != null) {
                hourlyDataMap.get(lastKey).add(trimTo176Bytes(cleanData));
            }
        }
    }

    private String trimTo176Bytes(String hex) {
        // 176 bytes = 352 hex chars
        if (hex.length() >= 352)
            return hex.substring(0, 352);

        // If short, pad with F (null)
        return String.format("%-" + 352 + "s", hex).replace(' ', 'F');
    }

    public void ExportHourly(View view) {

        if (hourlyDataMap.isEmpty()) {
            Toast.makeText(this, "⚠ No hourly data available!", Toast.LENGTH_SHORT).show();
            return;
        }

        new Handler().postDelayed(() -> {

            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
            Workbook workbook = null;
            Sheet sheet = null;

            try {
                // File name: <meter>_HourlyLog.xls
                String fileName = mDeviceName.replaceAll("[^a-zA-Z0-9-_\\.]", "_") + "_hourly_log.xls";

                File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!downloadsDir.exists()) downloadsDir.mkdirs();

                File file = new File(downloadsDir, fileName);

                workbook = new HSSFWorkbook();
                sheet = workbook.createSheet("Hourly Logs");

                // ---------- HEADER ----------
                Row headerRow = sheet.createRow(0);
                headerRow.createCell(0).setCellValue("Sr No.");
                headerRow.createCell(1).setCellValue("Day No.");
                headerRow.createCell(2).setCellValue("Meter Serial");
                headerRow.createCell(3).setCellValue("Encrypted Packet (176 Bytes)");
                headerRow.createCell(4).setCellValue("Retrieving Timestamp");

                int rowIndex = 1;
                int serial = 1;

                for (String day : hourlyDataMap.keySet()) {

                    ArrayList<String> packets = hourlyDataMap.get(day);

                    for (String rawPacket : packets) {

                        // Clean spaces & ensure exactly 176 bytes (352 hex chars)
                        String packet = rawPacket.replace(" ", "").trim();

                        if (!packet.matches("^[A-Fa-f0-9]+$") || packet.length() < 352) {
                            Log.e("Hourly Export", "Skipping invalid packet: " + rawPacket);
                            continue;
                        }

                        Row row = sheet.createRow(rowIndex++);
                        row.createCell(0).setCellValue(serial++);
                        row.createCell(1).setCellValue(day);
                        row.createCell(2).setCellValue(mDeviceName);
                        row.createCell(3).setCellValue(packet);
                        row.createCell(4).setCellValue(dateFormat.format(new Date()));
                    }
                }

                FileOutputStream fos = new FileOutputStream(file);
                workbook.write(fos);
                fos.close();

                Toast.makeText(this, "📁 Saved: Downloads/" + fileName, Toast.LENGTH_LONG).show();

            } catch (Exception e) {
                Toast.makeText(this, "❌ Export error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            } finally {
                if (workbook != null) {
                    try { workbook.close(); } catch (IOException ignored) {}
                }
            }

        }, 2000); // ⏳ 2-second delay ensures BLE logs complete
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

    static IntentFilter makeGattUpdateIntentFilter() {
        final IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(BluetoothLeService.ACTION_GATT_CONNECTED);
        intentFilter.addAction(BluetoothLeService.ACTION_GATT_DISCONNECTED);
        intentFilter.addAction(BluetoothLeService.ACTION_GATT_SERVICES_DISCOVERED);
        intentFilter.addAction(BluetoothLeService.ACTION_DATA_AVAILABLE);
        return intentFilter;
    }

    @Override
    public void onCheckedChanged(CompoundButton compoundButton, boolean isChecked) {

        switch (compoundButton.getId()) {
            case R.id.nb_switch:
                if (isChecked) {
                    nb_en_flag = 1;
                    plaintext[0] = 0x55;
                    plaintext[1] = 0x13;
                    plaintext[2] = 0x0F;
                    byte[] newPlaintext = new byte[3];

// Copy the existing plaintext data to the new array
                    System.arraycopy(plaintext, 0, newPlaintext, 0, 3);

// Copy the encrypted data to the new array, starting from the end of the existing plaintext data
                    plaintext = newPlaintext;
                    int newSize = plaintext.length + 1;

// Create a new array with the increased size
                    newPlaintext = new byte[newSize];

// Copy the existing plaintext data to the new array
                    System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);

// Add 0x12 at the end of the new array
                    newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;

                    plaintext = newPlaintext;

                   // code for check the write characteristics is not null
                    if (mwriteCharacteristic == null || mBluetoothLeService == null) {
                        Toast.makeText(this, "Device not ready. Please reconnect.", Toast.LENGTH_SHORT).show();
                        Log.e("DebugWindow", "Write failed: mwriteCharacteristic or mBluetoothLeService is null");
                        return;
                    }

                    mwriteCharacteristic.setValue(plaintext);
                    mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
                } else {
                    nb_en_flag = 0;
                    plaintext[0] = 0x55;
                    plaintext[1] = 0x13;
                    plaintext[2] = 0x10;
                    byte[] newPlaintext = new byte[3];

// Copy the existing plaintext data to the new array
                    System.arraycopy(plaintext, 0, newPlaintext, 0, 3);

// Copy the encrypted data to the new array, starting from the end of the existing plaintext data
                    plaintext = newPlaintext;
                    int newSize = plaintext.length + 1;

// Create a new array with the increased size
                    newPlaintext = new byte[newSize];

// Copy the existing plaintext data to the new array
                    System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);

// Add 0x12 at the end of the new array
                    newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;

// Use the newPlaintext array going forward
                    plaintext = newPlaintext;
                    mwriteCharacteristic.setValue(plaintext);
                    mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
                }
                break;

            default:
                throw new IllegalStateException("Unexpected value: " + compoundButton.getId());
        }
    }

    public void nb_cmd_config(View view) throws Exception {
        String at_command = editText.getText().toString();
        at_command += "\r\n";
        debug_logtv.append("\r\nsent cmd: " + at_command + "\r\n");
        byte[] ATCommandsChars = at_command.getBytes(StandardCharsets.UTF_8);
        int blockSize = 16;
        int bufferSize = ((ATCommandsChars.length + blockSize - 1) / blockSize) * blockSize;

        // Allocate the buffer
        byte[] data_encrypt = new byte[bufferSize];
        data_encrypt[0] = 0x55; // length of the data
        data_encrypt[1] = (byte) at_command.length(); // length of the data
        System.arraycopy(ATCommandsChars, 0, data_encrypt, 2, at_command.length());
        data_after_encrypt = encrypt(data_encrypt, key);
        encrypt_print(data_after_encrypt);
        plaintext[0] = 0x55;
        plaintext[1] = 0x13;
        plaintext[2] = 0x11;
        plaintext[3] = (byte) data_after_encrypt.length;
        int newSize = 4 + data_after_encrypt.length;
        byte[] newPlaintext = new byte[newSize];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, 4);

// Copy the encrypted data to the new array, starting from the end of the existing plaintext data
        System.arraycopy(data_after_encrypt, 0, newPlaintext, 4, data_after_encrypt.length);

// Use the newPlaintext array going forward
        plaintext = newPlaintext;
        newSize = plaintext.length + 1;

// Create a new array with the increased size
        newPlaintext = new byte[newSize];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);

// Add 0x12 at the end of the new array
        newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;

// Use the newPlaintext array going forward
        plaintext = newPlaintext;
        mwriteCharacteristic.setValue(plaintext);
        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
    }

    private void encrypt_print(byte[] data_enc) {
        StringBuilder stringBuilder = new StringBuilder();
        for (byte b : data_enc) {
            stringBuilder.append(String.format("%02X ", b));
        }
        Log.d(TAG, "ENCRYPTED VALUE: " + stringBuilder.toString().trim());
    }

    public static byte[] encrypt(byte[] data, byte[] key) throws Exception {
        SecretKeySpec secretKeySpec = new SecretKeySpec(key, "AES");
        Cipher cipher = Cipher.getInstance("AES/ECB/PKCS7Padding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec);
        return cipher.doFinal(data);
    }

    public void eeprom_log_read_config(View view) throws Exception {
        plaintext[0] = 0x55;
        plaintext[1] = 0x13;
        plaintext[2] = 0x05;
        byte[] newPlaintext = new byte[3];

        System.arraycopy(plaintext, 0, newPlaintext, 0, 3);

        plaintext = newPlaintext;
        int newSize = plaintext.length + 1;

        newPlaintext = new byte[newSize];

        System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);

        newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;

        plaintext = newPlaintext;
        mwriteCharacteristic.setValue(plaintext);
        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
    }

    public void eeprom_event_read_config(View view) throws Exception {
        plaintext[0] = 0x55;
        plaintext[1] = 0x13;
        plaintext[2] = 0x06;
        byte[] newPlaintext = new byte[3];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, 3);

// Copy the encrypted data to the new array, starting from the end of the existing plaintext data
        plaintext = newPlaintext;
        int newSize = plaintext.length + 1;

// Create a new array with the increased size
        newPlaintext = new byte[newSize];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);

// Add 0x12 at the end of the new array
        newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;

// Use the newPlaintext array going forward
        plaintext = newPlaintext;
        mwriteCharacteristic.setValue(plaintext);
        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
    }

    public void hourly_log(View view) throws Exception {
        // Prepare the service to expect 168 bytes
        mBluetoothLeService.prepareForIncomingData(168);

        // Construct the command: [0x55, 0x15, 0x04, 0xAA]
        plaintext[0] = 0x55;
        plaintext[1] = 0x15;
        plaintext[2] = 0x04;

        byte[] newPlaintext = new byte[4];
        System.arraycopy(plaintext, 0, newPlaintext, 0, 3);
        newPlaintext[3] = (byte) 0xAA;

        // Set and send the command
        plaintext = newPlaintext;
        mwriteCharacteristic.setValue(plaintext);
        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);

        Log.d(TAG, "Sent hourly log command, expecting 168-byte response.");
    }

    public void hourly_erase_log(View view) throws Exception {
        plaintext[0] = 0x55;
        plaintext[1] = 0x15;
        plaintext[2] = 0x05;

        byte[] newPlaintext = new byte[3];
        System.arraycopy(plaintext, 0, newPlaintext, 0, 3);

        plaintext = newPlaintext;
        int newSize = plaintext.length+1;
        newPlaintext = new byte[newSize];

        System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);
        newPlaintext[newPlaintext.length-1] = (byte) 0xAA;

        // Set and send the command
        plaintext = newPlaintext;
        Log.d(TAG, "Erase CMD bytes: " + Arrays.toString(plaintext));

        mwriteCharacteristic.setValue(plaintext);
        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);

        Log.d(TAG, "Sent hourly log erase command");
    }


    public void factory_reset_config(View view) throws Exception {
        Log.d("FactoryReset", "Button clicked!");  // Log to confirm button click
        plaintext[0] = 0x55;
        plaintext[1] = 0x15;
        plaintext[2] = 0x01;
        Log.d("FactoryReset", "Initial plaintext set: " + Arrays.toString(plaintext));

        byte[] newPlaintext = new byte[3];

        System.arraycopy(plaintext, 0, newPlaintext, 0, 3);
        Log.d("FactoryReset", "New plaintext after copy: " + Arrays.toString(newPlaintext));


        plaintext = newPlaintext;
        int newSize = plaintext.length + 1;

// Create a new array with the increased size
        newPlaintext = new byte[newSize];
        Log.d("FactoryReset", "New plaintext array size: " + newPlaintext.length);

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);
        Log.d("FactoryReset", "Plaintext after second copy: " + Arrays.toString(newPlaintext));

// Add 0x12 at the end of the new array
        newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;
        Log.d("FactoryReset", "Plaintext after adding 0xAA: " + Arrays.toString(newPlaintext));


// Use the newPlaintext array going forward
        plaintext = newPlaintext;
        mwriteCharacteristic.setValue(plaintext);
        Log.d("FactoryReset", "Write characteristic with new data: " + Arrays.toString(plaintext));

        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
    }

    // here implementing password for data base reset
    public void onButtonClick(View view) {
        // Ask for the password before executing the function
        showPasswordDialog(view);
    }

    private void showPasswordDialog(View view) {
        // Create an AlertDialog to ask for the password
        AlertDialog.Builder builder = new AlertDialog.Builder(view.getContext());
        builder.setTitle("Enter Password");

        // Set up the input field
        final EditText input = new EditText(view.getContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        builder.setView(input);

        // Set up the dialog buttons
        builder.setPositiveButton("OK", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                // Get the entered password
                String enteredPassword = input.getText().toString();

                // Static password to check against
                String correctPassword = "CAPITAL@123";

                // Check if the entered password matches the static one
                if (enteredPassword.equals(correctPassword)) {
                    try {
                        // Call the original function if password is correct
                        database_reset_config(view);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                } else {
                    // Password is incorrect
                    Toast.makeText(view.getContext(), "Incorrect password", Toast.LENGTH_SHORT).show();
                }
            }
        });

        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    public void database_reset_config(View view) throws Exception {
        plaintext[0] = 0x55;
        plaintext[1] = 0x15;
        plaintext[2] = 0x02;
        byte[] newPlaintext = new byte[3];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, 3);

// Copy the encrypted data to the new array, starting from the end of the existing plaintext data
        plaintext = newPlaintext;
        int newSize = plaintext.length + 1;

// Create a new array with the increased size
        newPlaintext = new byte[newSize];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);

// Add 0x12 at the end of the new array
        newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;

// Use the newPlaintext array going forward
        plaintext = newPlaintext;
        mwriteCharacteristic.setValue(plaintext);
        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
    }


    public void factory_prod_config(View view) throws Exception {
        plaintext[0] = 0x55;
        plaintext[1] = 0x15;
        plaintext[2] = 0x03;
        byte[] newPlaintext = new byte[3];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, 3);

// Copy the encrypted data to the new array, starting from the end of the existing plaintext data
        plaintext = newPlaintext;
        int newSize = plaintext.length + 1;

// Create a new array with the increased size
        newPlaintext = new byte[newSize];

// Copy the existing plaintext data to the new array
        System.arraycopy(plaintext, 0, newPlaintext, 0, plaintext.length);

// Add 0x12 at the end of the new array
        newPlaintext[newPlaintext.length - 1] = (byte) 0xAA;

// Use the newPlaintext array going forward
        plaintext = newPlaintext;
        mwriteCharacteristic.setValue(plaintext);
        mBluetoothLeService.writeCharacteristic(mwriteCharacteristic);
    }
    public void exitApp(View view) {
        System.exit(0);
    }


}