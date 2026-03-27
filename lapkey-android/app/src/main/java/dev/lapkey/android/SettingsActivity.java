package dev.lapkey.android;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class SettingsActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "lapkey_prefs";
    private static final String KEY_URL    = "server_url";
    private static final String KEY_TOKEN  = "server_token";

    private TextInputEditText urlInput;
    private TextInputEditText tokenInput;
    private MaterialButton    saveBtn;
    private MaterialButton    testBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        Toolbar toolbar = findViewById(R.id.toolbar_settings);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Settings");
        }

        urlInput   = findViewById(R.id.input_url);
        tokenInput = findViewById(R.id.input_token);
        saveBtn    = findViewById(R.id.btn_save);
        testBtn    = findViewById(R.id.btn_test);

        // Load saved values
        var prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        urlInput.setText(prefs.getString(KEY_URL, ""));
        tokenInput.setText(prefs.getString(KEY_TOKEN, ""));

        saveBtn.setOnClickListener(v -> saveSettings());
        testBtn.setOnClickListener(v -> testConnection());
    }

    private void saveSettings() {
        String url   = urlInput.getText() != null ? urlInput.getText().toString().trim() : "";
        String token = tokenInput.getText() != null ? tokenInput.getText().toString().trim() : "";

        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(token)) {
            Toast.makeText(this, "Both URL and token are required", Toast.LENGTH_SHORT).show();
            return;
        }

        // Ensure URL doesn't have trailing slash issues
        if (!url.startsWith("http")) {
            url = "https://" + url;
        }

        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(KEY_URL, url)
                .putString(KEY_TOKEN, token)
                .apply();

        Toast.makeText(this, "✓ Saved!", Toast.LENGTH_SHORT).show();
    }

    private void testConnection() {
        String url   = urlInput.getText() != null ? urlInput.getText().toString().trim() : "";
        String token = tokenInput.getText() != null ? tokenInput.getText().toString().trim() : "";

        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(token)) {
            Toast.makeText(this, "Enter URL and token first", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!url.startsWith("http")) url = "https://" + url;

        String pingUrl = url.endsWith("/") ? url + "api/ping" : url + "/api/ping";

        testBtn.setEnabled(false);
        testBtn.setText("Testing...");

        OkHttpClient client  = new OkHttpClient();
        Request       request = new Request.Builder()
                .url(pingUrl)
                .get()
                .header("X-Lapkey-Token", token)
                .build();

        final String finalUrl = url;
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    testBtn.setEnabled(true);
                    testBtn.setText("Test Connection");
                    Toast.makeText(SettingsActivity.this,
                            "✗ Cannot reach server: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) {
                runOnUiThread(() -> {
                    testBtn.setEnabled(true);
                    testBtn.setText("Test Connection");
                    if (response.isSuccessful()) {
                        // Auto-save on successful test
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                .edit()
                                .putString(KEY_URL, finalUrl)
                                .putString(KEY_TOKEN, token)
                                .apply();
                        Toast.makeText(SettingsActivity.this,
                                "✓ Connected! Settings saved.",
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(SettingsActivity.this,
                                "✗ Server responded: " + response.code(),
                                Toast.LENGTH_SHORT).show();
                    }
                    if (response.body() != null) {
                        response.close();
                    }
                });
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
