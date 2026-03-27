package dev.lapkey.android;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.button.MaterialButton;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME  = "lapkey_prefs";
    private static final String KEY_URL     = "server_url";
    private static final String KEY_TOKEN   = "server_token";

    private OkHttpClient httpClient;
    private SharedPreferences prefs;
    private TextView statusText;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        prefs      = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        httpClient = new OkHttpClient();
        statusText = findViewById(R.id.status_text);

        // Wire up all buttons
        wireButton(R.id.btn_lock,        "lock");
        wireButton(R.id.btn_sleep,       "sleep");
        wireButton(R.id.btn_mute,        "mute");
        wireButton(R.id.btn_volume_up,   "volumeup");
        wireButton(R.id.btn_volume_down, "volumedown");
        wireButton(R.id.btn_playpause,   "playpause");
        wireButton(R.id.btn_taskmanager, "taskmanager");
        wireButton(R.id.btn_screenshot,  "screenshot");
    }

    private void wireButton(int buttonId, String command) {
        MaterialButton btn = findViewById(buttonId);
        btn.setOnClickListener(v -> sendCommand(command, btn));
    }

    private void sendCommand(String command, MaterialButton btn) {
        String url   = prefs.getString(KEY_URL, "").trim();
        String token = prefs.getString(KEY_TOKEN, "").trim();

        if (url.isEmpty() || token.isEmpty()) {
            showStatus("⚠ Set server URL and token in Settings first", false);
            return;
        }

        // Visual feedback — disable button while request is in flight
        btn.setEnabled(false);
        showStatus("Sending " + command + "...", true);

        String fullUrl = url.endsWith("/") ? url + "api/cmd/" + command
                                           : url + "/api/cmd/" + command;

        Request request = new Request.Builder()
                .url(fullUrl)
                .post(RequestBody.create(new byte[0]))
                .header("X-Lapkey-Token", token)
                .build();

        httpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                mainHandler.post(() -> {
                    btn.setEnabled(true);
                    showStatus("✗ " + e.getMessage(), false);
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                boolean ok = response.isSuccessful();
                String  body = response.body() != null ? response.body().string() : "";
                mainHandler.post(() -> {
                    btn.setEnabled(true);
                    if (ok) {
                        showStatus("✓ " + command + " executed", true);
                    } else if (response.code() == 401) {
                        showStatus("✗ Invalid token — check Settings", false);
                    } else {
                        showStatus("✗ Error " + response.code(), false);
                    }
                });
            }
        });
    }

    private void showStatus(String message, boolean success) {
        statusText.setText(message);
        statusText.setTextColor(getColor(success ? R.color.status_ok : R.color.status_error));
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
