package com.simtoolkit;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.os.Handler;
import android.os.Looper;

public class MainActivity extends Activity {
    private LinearLayout page;
    private String screen = "home";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        showHome();
    }

    @Override protected void onResume() {
        super.onResume();
        if ("server".equals(screen)) showServer();
        if (pendingStart && hasStorageAccess()) { pendingStart = false; startServer(); }
    }
    private boolean pendingStart;

    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24), dp(16), dp(24), dp(12)); layout.setBackgroundColor(0xfffafafa); return layout;
    }
    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color); return view;
    }
    private void showHome() {
        screen = "home"; page = column(); page.setPadding(dp(30), dp(24), dp(30), 0);
        TextView back = text("←", 34, 0xff333333); page.addView(back);
        TextView title = text("Airtel Alert 2", 34, 0xff333333); LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, dp(96)); tp.topMargin = dp(24); title.setGravity(Gravity.CENTER_VERTICAL); page.addView(title, tp);
        String[] items = {"Customer Care", "Activate Other VAS Service", "Deactivate VAS Service", "Help", "My Bookmarks"};
        for (String item : items) {
            TextView row = text(item, 20, 0xff111111); row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, dp(96)); page.addView(row, rp);
        }
        View spacer = new View(this); page.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1));
        Button more = new Button(this); more.setText("⋯\nMore"); more.setAllCaps(false); more.setOnClickListener(v -> showBookmarksSheet());
        page.addView(more, new LinearLayout.LayoutParams(-1, dp(76)));
        setContentView(page);
    }

    private void showBookmarksSheet() {
        LinearLayout sheet = new LinearLayout(this); sheet.setPadding(dp(24), dp(20), dp(24), dp(18)); sheet.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("My Bookmarks", 18, 0xff333333); sheet.addView(title, new LinearLayout.LayoutParams(-1, dp(64)));
        Button moreBookmarks = new Button(this); moreBookmarks.setText("More Bookmarks"); moreBookmarks.setAllCaps(false);
        moreBookmarks.setOnClickListener(v -> { if (bookmarkDialog != null) bookmarkDialog.dismiss(); showServer(); }); sheet.addView(moreBookmarks);
        bookmarkDialog = new AlertDialog.Builder(this).setView(sheet).create(); bookmarkDialog.show();
    }
    private AlertDialog bookmarkDialog;

    private void showServer() {
        screen = "server"; page = column();
        TextView heading = text("Sim Tool Kit", 26, 0xff202124); page.addView(heading);
        TextView intro = text("Share phone files with a computer on the same Wi-Fi network.", 16, 0xff555555);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2); ip.topMargin = dp(12); page.addView(intro, ip);
        TextView status = text(FtpForegroundService.isRunning() ? "Server is running" : "Server is stopped", 18, FtpForegroundService.isRunning() ? 0xff16833b : 0xff666666);
        status.setGravity(Gravity.CENTER_VERTICAL); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(68)); sp.topMargin = dp(30); page.addView(status, sp);
        String address = NetworkUtils.ipv4();
        TextView url = text(FtpForegroundService.isRunning() ? "ftp://" + (address == null ? "<phone-ip>" : address) + ":2221/" : "Start the server to get the connection address.", 17, 0xff222222);
        page.addView(url);
        TextView credentials = text("User ID   stk3349\nPassword  stk3349\nShared folder  Internal storage", 16, 0xff555555);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2); cp.topMargin = dp(24); page.addView(credentials, cp);
        TextView permissions = text("The server shares accessible internal storage. Keep credentials private and use a trusted Wi-Fi network.", 14, 0xff777777);
        cp = new LinearLayout.LayoutParams(-1, -2); cp.topMargin = dp(18); page.addView(permissions, cp);
        View spacer = new View(this); page.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1));
        Button toggle = new Button(this); toggle.setText(FtpForegroundService.isRunning() ? "Stop server" : "Start server"); toggle.setAllCaps(false);
        toggle.setOnClickListener(v -> { if (FtpForegroundService.isRunning()) stopServer(); else requestStart(); });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(58)); bp.bottomMargin = dp(18); page.addView(toggle, bp);
        setContentView(page);
    }

    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }
    private void requestStart() {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            pendingStart = true;
            new AlertDialog.Builder(this).setTitle("Allow access to phone storage")
                .setMessage("Sim Tool Kit needs all-files access to share internal storage with your computer.")
                .setNegativeButton("Cancel", (d,w) -> pendingStart = false)
                .setPositiveButton("Continue", (d,w) -> {
                    try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                }).show();
            return;
        }
        if (Build.VERSION.SDK_INT < 30 && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingStart = true; requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 10); return;
        }
        startServer();
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == 10 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startServer();
        else { pendingStart = false; Toast.makeText(this, "Storage access is needed to share files.", Toast.LENGTH_LONG).show(); }
    }
    private void startServer() {
        Intent intent = new Intent(this, FtpForegroundService.class).setAction(FtpForegroundService.ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent); else startService(intent);
        showServer();
        new Handler(Looper.getMainLooper()).postDelayed(() -> { if ("server".equals(screen)) showServer(); }, 800);
    }
    private void stopServer() {
        startService(new Intent(this, FtpForegroundService.class).setAction(FtpForegroundService.ACTION_STOP)); showServer();
    }
    @Override public void onBackPressed() { if ("server".equals(screen)) showHome(); else super.onBackPressed(); }
}
