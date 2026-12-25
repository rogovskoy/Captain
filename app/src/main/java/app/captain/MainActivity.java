package app.captain;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import java.io.File;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String[] files = {"Qwen3.5-4B-Q4_K_M.gguf", "Qwen3.5-2B-Q4_K_M.gguf"};
    private final String[] repos = {"Qwen3.5-4B-GGUF", "Qwen3.5-2B-GGUF"};
    private Spinner choice;
    private TextView info;

    private File file() { return new File(getExternalFilesDir(null), files[choice.getSelectedItemPosition()]); }

    // id загрузки хранится в настройках, чтобы пережить перезапуск приложения
    private int downloadState() {
        long id = getPreferences(0).getLong(file().getName(), -1);
        DownloadManager dm = getSystemService(DownloadManager.class);
        try (android.database.Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
            return c.moveToFirst() ? c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) : 0;
        }
    }

    private boolean ready() {
        int s = downloadState();
        return file().exists() && (s == 0 || s == DownloadManager.STATUS_SUCCESSFUL);
    }

    private void download() {
        int s = downloadState();
        if (ready() || (s != 0 && s != DownloadManager.STATUS_FAILED && s != DownloadManager.STATUS_SUCCESSFUL)) return;
        int i = choice.getSelectedItemPosition();
        Uri url = Uri.parse("https://huggingface.co/unsloth/" + repos[i] + "/resolve/main/" + files[i]);
        long id = getSystemService(DownloadManager.class).enqueue(new DownloadManager.Request(url)
                .setTitle(files[i]).setDestinationInExternalFilesDir(this, null, files[i]));
        getPreferences(0).edit().putLong(files[i], id).apply();
    }

    private void button(LinearLayout box, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        box.addView(b);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 120, 48, 48);
        TextView title = new TextView(this);
        title.setText("Captain");
        title.setTextSize(36);
        box.addView(title);
        choice = new Spinner(this);
        choice.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Qwen3.5 4B (умнее)", "Qwen3.5 2B (быстрее)"}));
        box.addView(choice);
        button(box, "Скачать модель", this::download);
        button(box, "Запустить", () -> {
            if (!ready()) { Toast.makeText(this, "Сначала скачайте модель", Toast.LENGTH_SHORT).show(); return; }
            startForegroundService(new Intent(this, ServerService.class).putExtra("model", file().getAbsolutePath()));
        });
        button(box, "Остановить", () -> stopService(new Intent(this, ServerService.class)));
        info = new TextView(this);
        info.setTextSize(18);
        box.addView(info);
        setContentView(box);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            float temp = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            int s = downloadState();
            String model = ready() ? "скачана" : s == DownloadManager.STATUS_RUNNING ? "скачивается (см. шторку)"
                    : s == DownloadManager.STATUS_FAILED ? "ошибка загрузки" : s == 0 ? "не скачана" : "ждёт сеть";
            info.setText("\nМодель: " + model + "\nСервер: " + ServerService.status
                    + "\nСкорость: " + ServerService.speed + "\nБатарея: " + temp + " °C");
            handler.postDelayed(this, 1000);
        }
    };
    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(tick); }
}
