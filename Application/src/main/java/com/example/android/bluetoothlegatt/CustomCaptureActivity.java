package com.example.android.bluetoothlegatt;


import android.os.Bundle;
import android.widget.RelativeLayout;

import com.journeyapps.barcodescanner.CaptureActivity;
import com.journeyapps.barcodescanner.ViewfinderView;

public class CustomCaptureActivity extends CaptureActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setContentView(R.layout.custom_scanner_layout); // ✅ Use your custom layout
        super.onCreate(savedInstanceState);

        ViewfinderView viewfinderView = findViewById(R.id.viewfinder_view);
        if (viewfinderView != null) {
            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                    600, 600); // You can tweak size
            params.addRule(RelativeLayout.CENTER_IN_PARENT);
            viewfinderView.setLayoutParams(params);
        }
    }
}


//public class CustomCaptureActivity extends CaptureActivity {
//
//    @Override
//    protected void onCreate(Bundle savedInstanceState) {
//        super.onCreate(savedInstanceState);
//
//        // Find the ViewfinderView which is the scanning area
//        ViewfinderView viewfinderView = findViewById(R.id.viewfinder_view);
//
//        if (viewfinderView != null) {
//            // Modify the size of the scanning area (e.g., 200dp x 200dp)
//            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
//                    (int) getResources().getDimension(android.R.dimen.app_icon_size), // Convert dp to px
//                    (int) getResources().getDimension(android.R.dimen.app_icon_size)  // Convert dp to px
//            );
//
//            params.addRule(RelativeLayout.CENTER_IN_PARENT);  // Center the scanning area
//            viewfinderView.setLayoutParams(params);  // Apply the new layout parameters
//        }
//
//    }
//
//}
