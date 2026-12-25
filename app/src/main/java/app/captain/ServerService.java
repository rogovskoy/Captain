package app.captain;

import android.app.*;
import android.content.Intent;
import android.os.*;
import java.lang.Process;
import java.io.*;

public class ServerService extends Service {
    static volatile String status = "Остановлен", speed = "—";
    private Process process;
    private PowerManager.WakeLock lock;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (process != null && process.isAlive()) return START_NOT_STICKY;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("c", "Captain", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "c").setContentTitle("Captain работает")
                .setSmallIcon(android.R.drawable.stat_sys_upload).build());
        String model = intent == null ? null : intent.getStringExtra("model");
        if (model == null) { stopSelf(); return START_NOT_STICKY; }
        try {
            process = new ProcessBuilder(
                    getApplicationInfo().nativeLibraryDir + "/libllamaserver.so",
                    "-m", model, "-t", "4", "-c", "4096",
                    "--host", "127.0.0.1", "--port", "8080", "--reasoning", "off")
                    .redirectErrorStream(true).start();
            lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "captain:server");
            lock.acquire();
            status = "Загружаю модель…";
            Process p = process;
            new Thread(() -> read(p)).start();
        } catch (IOException e) { status = "Ошибка: " + e.getMessage(); stopSelf(); }
        return START_NOT_STICKY;
    }

    private void read(Process p) {
        String last = "";
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String line; (line = r.readLine()) != null; ) {
                last = line;
                if (line.contains("listening")) status = "Готов: порт 8080";
                if (line.contains("eval time") && !line.contains("prompt eval")) {
                    int a = line.lastIndexOf(','), b = line.indexOf("tokens per second");
                    if (a >= 0 && b > a) speed = line.substring(a + 1, b).trim() + " ток/с";
                }
            }
        } catch (IOException ignored) { }
        if (p == process) { status = "Сервер завершился: " + last; stopSelf(); }
    }

    @Override public void onDestroy() {
        if (process != null) {
            Process p = process;
            if (p.isAlive()) status = "Остановлен";
            process = null;
            p.destroy();
        }
        if (lock != null && lock.isHeld()) lock.release();
    }
}
