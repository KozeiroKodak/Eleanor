package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.os.Bundle;

/** Browser return only; cannot initiate a session or consume an unsolicited code. */
public final class DirectOAuthCallbackActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ConnectorsActivity.receiveCallback(getIntent());
        finish();
    }
}
