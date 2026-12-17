package com.hamza.hourcheck;

import android.app.admin.DeviceAdminReceiver;
import android.content.*;

/** Only used so the app can't be uninstalled in one tap. It asks for no other powers. */
public class Admin extends DeviceAdminReceiver {
    @Override public CharSequence onDisableRequested(Context c, Intent i) { return "This lets Hour Check be removed. The safe way is inside the app: Ask to turn off."; }
}
