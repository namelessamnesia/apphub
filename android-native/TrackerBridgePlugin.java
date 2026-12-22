package app.michel.x;

import android.content.Context;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Принимает от страницы числа по дням и кладёт их туда, откуда их читает TrackerProvider. */
@CapacitorPlugin(name = "TrackerBridge")
public class TrackerBridgePlugin extends Plugin {
    @PluginMethod
    public void push(PluginCall call) {
        String days = call.getString("days");
        if (days == null || days.length() > 100000) {
            call.reject("bad data");
            return;
        }
        getContext().getSharedPreferences("tracker", Context.MODE_PRIVATE).edit().putString("days", days).apply();
        call.resolve();
    }
}
