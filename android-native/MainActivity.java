package app.michel.x;

import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(TrackerBridgePlugin.class);
        super.onCreate(savedInstanceState);
    }
}
