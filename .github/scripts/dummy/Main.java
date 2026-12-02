package dummy;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.TextView;

/** Fake test app: shows its package name in big letters. Used only on the test emulator. */
public class Main extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        TextView t = new TextView(this);
        t.setText("DUMMY " + getPackageName());
        t.setTextSize(24);
        t.setPadding(40, 200, 40, 40);
        setContentView(t);
    }
}
