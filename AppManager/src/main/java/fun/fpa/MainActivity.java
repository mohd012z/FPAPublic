package fun.fpa;

import android.app.ProgressDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.AttributeSet;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

import fun.fpa.log.LogViewerActivity;
import fun.fpa.helper.AppHelper;
import fun.fpa.helper.ShizukuHelper;
import fun.fpa.patcher.AppSelectDialog;
import fun.fpa.patcher.PatchConfig;
import fun.fpa.patcher.Patcher_PrePatch;
import fun.fpa.provider.IAppInfoProvider;
import fun.fpa.scope.ModuleScopeProvider;
import fun.fpa.repo.RepoAct;
import fun.fpa.scope.ModuleScopeDialog;
import fun.fpa.scope.DaemonServiceController;
import fun.fpa.utils.DataUtils;
import fun.fpa.utils.FileUtils;
import fun.fpa.utils.SigningUtils;
import fun.fpa.utils.SystemFileSelector;
import fun.fpa.utils.UserUtils;
import fun.fpa.utils.async.Async;
import fun.fpa.user.UserManagementActivity;
import fun.fpa.databinding.ActivityMainBinding;
import fun.fpa.databinding.ApplistItemBinding;
import rikka.shizuku.Shizuku;

/** Main screen for processed applications, service status and common actions. */
public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    LinearLayout app_list;
    TextView tv_shizuku_status;

    private final ServiceConnection shizukuServiceConnection = new ServiceConnection() {
        /** Cache the connected remote service and refresh its status. */
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            if (service != null && service.pingBinder()) {
                FPAApp.service = IRemoteService.Stub.asInterface(service);
                DaemonServiceController.cacheRemoteService(FPAApp.service);
                try {
                    FPAApp.service.refreshXposedServices();
                    runOnUiThread(() -> {
                        updateShizukuStatus(true);
                        updateUserManageButtonVisibility();
                    });
                } catch (Exception e) {
                    Log.e("FPA_SCOPE", "Shizuku service err: ", e);
                }
            }
        }

        /** Clear the disconnected service and request reconnection. */
        @Override
        public void onServiceDisconnected(ComponentName name) {
            FPAApp.service = null;
            DaemonServiceController.cacheRemoteService(null);
            DaemonServiceController.connectDaemonInBackground();
            runOnUiThread(() -> {
                updateShizukuStatus(false);
                updateUserManageButtonVisibility();
            });
        }
    };
    static Runnable onAppListChanged = null;
    /** Request a refresh of the application list. */
    public static void callOnAppListChanged(){
        if(onAppListChanged != null){
            new Handler(Looper.getMainLooper()).post(onAppListChanged);
        }
    }
    /** Initialize the home layout and service status. */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        HiddenApiBypass.addHiddenApiExemptions("");
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        tv_shizuku_status = binding.tvShizukuStatus;
        app_list = binding.appListContainer;
        updateShizukuStatus(false);
        tv_shizuku_status.setOnClickListener(v -> onShizukuStatusBadgeClick());

        ensureAllFilesAccessPermission();

        binding.headPanel.setOnClickListener(v -> callOnAppListChanged());


        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        );

        binding.btnAdd.setOnClickListener(v -> {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.main_choose_app_title)
                    .setItems(R.array.main_add_app_actions, (dialog, which) -> {
                        if (which == 0) {
                            AppSelectDialog.createAppSelectDialog(this);
                        }else if (which == 1) {
                            SystemFileSelector.selectFiles(getString(R.string.main_select_apk_file_title), "*/*", file -> {
                                try {
                                    String cachePath = getCacheDir().getAbsolutePath() + "/cached_.apk";
                                    FileUtils.delete(new File(cachePath));
                                    try (InputStream ins = getContentResolver().openInputStream(file.getUri());
                                         OutputStream out = new FileOutputStream(cachePath)) {
                                        if (ins == null) {
                                            return;
                                        }
                                    DataUtils.copyStream(ins, out);
                                    }

                                    Patcher_PrePatch.doProcess(this, cachePath, null, false);
                                }catch (Exception e){
                                    Log.e("SystemFileSelector",Log.getStackTraceString(e));
                                }

                            });
                        }
                    }).show();

        });

        binding.btnAddSign.setOnClickListener(v -> {
            SignatureEditDialog.createDialog(this);
        });

        binding.btnUserManage.setOnClickListener(v -> {
            startActivity(new Intent(this, UserManagementActivity.class));
        });
        updateUserManageButtonVisibility();

        onAppListChanged = this::reloadPatchedAppList;
        reloadPatchedAppList();
        if (Environment.isExternalStorageManager()) {
            syncPatchedAppScopes();
        }

        if (!ShizukuHelper.hasPermission() && ShizukuHelper.isEnabled()){
            ShizukuHelper.requestPermission(result -> {
                if (result){
                    createBindShizukuService();
                }
            });
        }else if (ShizukuHelper.isEnabled() && ShizukuHelper.hasPermission()){
            createBindShizukuService();
        }

        RelativeLayout root = binding.main;
        WatermarkView mark = new WatermarkView(this);
        root.addView(mark,1,  new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        binding.btnRepo.setOnClickListener(v -> {
            startActivity(new Intent(this, RepoAct.class));
        });

        android.widget.Button help = new android.widget.Button(this);
        help.setText("Softrail diagnostics");
        binding.headPanel.addView(help);
        help.setOnClickListener(v -> showReadinessHelp());
        android.widget.Button inspect = new android.widget.Button(this);
        inspect.setText("Read-only file inspector");
        binding.headPanel.addView(inspect);
        inspect.setOnClickListener(v -> SystemFileSelector.selectFiles("Select a file for inspection", "*/*", file -> {
            final android.net.Uri uri = file.getUri();
            if (uri == null || !"content".equals(uri.getScheme())) {
                Toast.makeText(this, "Guardrail: select a document using the file picker.", Toast.LENGTH_LONG).show();
                return;
            }
            inspect.setEnabled(false);
            new Thread(() -> {
                String result;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new java.io.IOException("Document unavailable");
                    byte[] header = new byte[64];
                    int count = 0;
                    while (count < header.length) {
                        int n = in.read(header, count, header.length - count);
                        if (n <= 0) break;
                        count += n;
                    }
                    StringBuilder hex = new StringBuilder();
                    for (int i = 0; i < count; i++) hex.append(String.format(java.util.Locale.ROOT, "%02X ", header[i] & 255));
                    boolean elf = count >= 4 && header[0] == 127 && header[1] == 'E' && header[2] == 'L' && header[3] == 'F';
                    String diagnostic = "ELF magic not detected.";
                    if (elf) {
                        if (count < 16) {
                            diagnostic = "Rejected: truncated ELF identification.";
                        } else {
                            int cls = header[4] & 255;
                            int data = header[5] & 255;
                            int version = header[6] & 255;
                            int minimum = cls == 1 ? 52 : 64;
                            if ((cls != 1 && cls != 2) || (data != 1 && data != 2) || version != 1 || count < minimum) {
                                diagnostic = "Rejected: invalid or truncated ELF header.";
                            } else {
                                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(header).order(data == 1 ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN);
                                int machine = buffer.getShort(18) & 65535;
                                int size = buffer.getShort(cls == 1 ? 40 : 52) & 65535;
                                if (size != minimum || buffer.getInt(20) != 1) {
                                    diagnostic = "Rejected: inconsistent ELF header.";
                                } else {
                                    diagnostic = "ELF" + (cls == 1 ? "32" : "64") + ", machine " + machine + ", " + (data == 1 ? "little endian" : "big endian") + ". Header checks passed; sections and segments not validated.";
                                }
                            }
                        }
                    }
                    result = "Guardrail: read-only, maximum 64 bytes.\nSoftrail: " + diagnostic + "\n\n" + hex;
                } catch (Exception e) {
                    result = "Softrail: unable to read selected document.";
                }
                final String report = result;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    inspect.setEnabled(true);
                    new MaterialAlertDialogBuilder(this).setTitle("File header inspection").setMessage(report).setPositiveButton(android.R.string.ok, null).show();
                });
            }, "fpa-header-inspection").start();
        }));
        TextView edition = new TextView(this);
        edition.setText("PAKMONO Edition | Authorized testing only");
        edition.setTextColor(Color.rgb(0, 180, 170));
        edition.setTextSize(14);
        binding.headPanel.addView(edition);
        showDebugBuildNotice();
    }

    /** Warn when the APK uses built-in debug signing. */
    private void showReadinessHelp() {
        String next;
        if (!ShizukuHelper.isEnabled()) {
            next = "Shizuku is inactive. Check its status if you need service-dependent features.";
        } else if (!ShizukuHelper.hasPermission()) {
            next = "Shizuku permission is not granted. Review whether the feature you need requires it.";
        } else if (DaemonServiceController.getCachedRemoteService() == null) {
            next = "UserService is disconnected. Review the service status.";
        } else {
            next = "Service connected. Review logs and use only authorized test applications.";
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Softrail diagnostics")
                .setMessage(next + "\n\nAdvisory only: check logs, keep backups and verify APK signatures before installation. Native analysis engines are not yet integrated. This dialog does not grant permissions or override security checks.")
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void showDebugBuildNotice() {
        if (!BuildConfig.FPA_DEBUG_SIGNING) {
            return;
        }
        String expected = BuildConfig.FPA_DEBUG_CERT_SHA256;
        if (TextUtils.isEmpty(expected)) {
            return;
        }
        String actual = SigningUtils.getSelfCertSha256(this);
        if (!expected.equalsIgnoreCase(actual)) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Debug build")
                .setMessage("FPA uses a built-in debug signature. For testing only; do not distribute as a production release.")
                .setPositiveButton("Understood", null)
                .show();
    }

    /** Refresh user management and scope synchronization on resume. */
    @Override
    protected void onResume() {
        super.onResume();
        updateUserManageButtonVisibility();
        if (Environment.isExternalStorageManager()) {
            syncPatchedAppScopes();
        }
    }

    /** Bind the Shizuku user service. */
    private void createBindShizukuService() {
        Shizuku.UserServiceArgs args = DaemonServiceController.createUserServiceArgs();
        Shizuku.bindUserService(args, shizukuServiceConnection);
    }

    /** Handle service badge clicks according to readiness. */
    private void onShizukuStatusBadgeClick() {
        if (!ShizukuHelper.isEnabled()) {
            Toast.makeText(this, R.string.shizuku_disabled, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!ShizukuHelper.hasPermission()) {
            ShizukuHelper.requestPermission(granted -> {
                if (granted) {
                    createBindShizukuService();
                }
            });
            return;
        }
        showUserServiceVersionDialog();
    }

    /** Display local and remote service version information. */
    private void showUserServiceVersionDialog() {
        String remoteNonce = null;
        try {
            IRemoteService svc = FPAApp.service;
            if (svc != null && svc.asBinder() != null && svc.asBinder().pingBinder()) {
                remoteNonce = svc.getBuildNonce();
            }
        } catch (Throwable e) {
            Log.w("MainActivity", "getBuildNonce", e);
        }

        String remoteDisplay = remoteNonce != null ? remoteNonce : getString(R.string.user_service_remote_nonce_unknown);
        String hint;
        if (remoteNonce == null) {
            hint = getString(R.string.user_service_nonce_unknown);
        } else if (TextUtils.equals(remoteNonce, BuildConfig.BUILD_NONCE)) {
            hint = getString(R.string.user_service_nonce_match);
        } else {
            hint = getString(R.string.user_service_nonce_mismatch);
        }

        int declaredVersion = DaemonServiceController.getUserServiceVersionCode();
        String message = getString(
                R.string.user_service_version_message,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
                BuildConfig.BUILD_NONCE,
                remoteDisplay,
                declaredVersion,
                hint);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.user_service_version_title)
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.user_service_restart, (dialog, which) -> restartShizukuUserService())
                .show();
    }

    /** Restart the user service to recover from connection issues. */
    private void restartShizukuUserService() {
        Shizuku.UserServiceArgs args = DaemonServiceController.createUserServiceArgs();
        try {
            Shizuku.unbindUserService(args, shizukuServiceConnection, true);
        } catch (Throwable e) {
            Log.w("MainActivity", "unbindUserService", e);
        }
        FPAApp.service = null;
        DaemonServiceController.cacheRemoteService(null);
        updateShizukuStatus(false);
        updateUserManageButtonVisibility();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                Shizuku.bindUserService(args, shizukuServiceConnection);
            } catch (Throwable e) {
                Log.e("MainActivity", "bindUserService after restart", e);
                Toast.makeText(MainActivity.this, R.string.user_service_restart_failed, Toast.LENGTH_SHORT).show();
            }
        }, 400L);
    }

    /** Explain missing all-files access permission. */
    private void ensureAllFilesAccessPermission() {
        if (Environment.isExternalStorageManager()) {
            return;
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_hint_title)
                .setMessage(R.string.main_all_files_access_message)
                .setPositiveButton(R.string.main_open_settings, (dialog, which) -> openAllFilesAccessSettings())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Open the relevant system permission settings. */
    private void openAllFilesAccessSettings() {
        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
        intent.setData(Uri.parse("package:" + getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (Exception e) {
            Intent fallbackIntent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
            fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(fallbackIntent);
        }
    }

    /** Refresh the service status badge. */
    private void updateShizukuStatus(boolean enabled) {
        if (tv_shizuku_status == null) {
            return;
        }

        int textColor = ContextCompat.getColor(this, enabled
                ? R.color.shizuku_status_enabled_text
                : R.color.shizuku_status_disabled_text);
        int backgroundColor = ContextCompat.getColor(this, enabled
                ? R.color.shizuku_status_enabled_bg
                : R.color.shizuku_status_disabled_bg);

        tv_shizuku_status.setText(enabled ? R.string.shizuku_enabled : R.string.shizuku_disabled);
        tv_shizuku_status.setTextColor(textColor);
        tv_shizuku_status.setBackgroundTintList(ColorStateList.valueOf(backgroundColor));
    }

    /** Update user management visibility according to readiness. */
    private void updateUserManageButtonVisibility() {
        View btnUserManage = binding.btnUserManage;
        if (btnUserManage == null) {
            return;
        }
        boolean visible = UserUtils.getSelfUserId() == 0
                && ShizukuHelper.isEnabled()
                && ShizukuHelper.hasPermission()
                && DaemonServiceController.getCachedRemoteService() != null;
        btnUserManage.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    /** Scan processed apps and synchronize their scope files. */
    private static void syncPatchedAppScopes(){
        new Thread(()->{
            var provider = IAppInfoProvider.checkAndGetProvider(FPAApp.appContext);
            List<IAppInfoProvider.AppInfo> info = provider.queryAllAppInfo();
            for (IAppInfoProvider.AppInfo appInfo : info) {
                AppHelper.PatchAppInfo patchAppInfo = AppHelper.checkApkIsPatched(appInfo.apkPath);
                if (patchAppInfo != null) {
                    ModuleScopeProvider.syncScopeToFile(appInfo.packageName);
                }
            }
        }).start();

    }

    /** Reload processed applications and their action menus. */
    private void reloadPatchedAppList(){
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage(getString(R.string.main_loading_app_list));
        pd.setTitle(getString(R.string.dialog_please_wait));
        pd.setCancelable(false);
        pd.show();

        app_list.removeAllViews();

        new Thread(()->{
            var provider = IAppInfoProvider.checkAndGetProvider(this);
            List<IAppInfoProvider.AppInfo> info = provider.queryAllAppInfo();
            for (IAppInfoProvider.AppInfo appInfo : info) {
                AppHelper.PatchAppInfo patchAppInfo = AppHelper.checkApkIsPatched(appInfo.apkPath);
                if (patchAppInfo != null) {
                    ModuleScopeProvider.syncScopeToFile(appInfo.packageName);
                    runOnUiThread(()->{
                        ApplistItemBinding itemBinding = ApplistItemBinding.inflate(LayoutInflater.from(this), app_list, false);
                        ViewGroup app_root = (ViewGroup) itemBinding.getRoot();

                        itemBinding.appitemIcon.setImageDrawable(provider.getAppIconByPackageName(appInfo.packageName));

                        itemBinding.appitemName.setText(getString(R.string.main_app_name_format, appInfo.name, getHookCoreDesc(patchAppInfo.core_type), String.valueOf(patchAppInfo.vercode)));
                        itemBinding.appitemVersion.setText(getString(R.string.main_app_version_format, appInfo.versionName, String.valueOf(appInfo.versionCode)));
                        itemBinding.appitemPkgname.setText(appInfo.packageName);

                        app_root.setOnClickListener(v -> {
                            if (patchAppInfo.vercode < 36) {
                                Toast.makeText(MainActivity.this, R.string.main_scope_requires_core_update, Toast.LENGTH_SHORT).show();
                                return;
                            }
                            ModuleScopeDialog.show(MainActivity.this, appInfo.packageName);
                        });

                        app_list.addView(app_root);

                        app_root.setOnLongClickListener(v -> {
                            new MaterialAlertDialogBuilder(MainActivity.this)
                                    .setTitle(R.string.main_app_operations_title)
                                    .setItems(R.array.main_app_operation_actions, (dialog, which) -> {
                                        if (which == 0){
                                            if (ShizukuHelper.hasPermission() && FPAApp.service != null){
                                                Async.runLoading(MainActivity.this, operator -> {
                                                    operator.setText(getString(R.string.main_dexopt_running));
                                                    FPAApp.service.doDexOpt(appInfo.packageName);
                                                    runOnUiThread(()->{
                                                        Toast.makeText(this, getString(R.string.main_dexopt_complete), Toast.LENGTH_SHORT).show();
                                                    });

                                                });
                                            }else {
                                                Toast.makeText(MainActivity.this, R.string.shizuku_disabled, Toast.LENGTH_SHORT).show();
                                            }
                                        }else if (which == 1){
                                            startActivity(LogViewerActivity.createIntent(MainActivity.this, appInfo.packageName, appInfo.name));
                                        }else if (which == 2){
                                            Patcher_PrePatch.doProcess(this, appInfo.apkPath, appInfo.splitPath, true);
                                        }

                                    }).show();

                            return true;

                        });
                    });
                }
            }

            runOnUiThread(()-> pd.dismiss());
        }).start();
    }

    /** Convert core identifiers into display names. */
    private String getHookCoreDesc(int hook_core) {
        return switch (hook_core) {
            case PatchConfig.HOOK_CORE_LSPLANT -> "LSPlant";
            case PatchConfig.HOOK_CORE_PINE -> "Pine";
            case PatchConfig.HOOK_CORE_LSPLANT_NOINLINE -> "LSPlantNoInline";
            default -> "Unknown";
        };
    }

    /** Draw the project safety notice. */
    public class WatermarkView extends View {
        private static final String NOTICE = "For authorized security testing only. Unlawful use is prohibited.";
        private Paint paint;

        /** Initialize the watermark view. */
        public WatermarkView(Context context) {
            super(context);
            init();
        }

        /** Initialize the watermark view from XML. */
        public WatermarkView(Context context, AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        /** Configure the watermark paint. */
        private void init() {
            paint = new Paint();
            paint.setColor(Color.GRAY);
            paint.setTextSize(30);
            paint.setAntiAlias(true);
            paint.setAlpha(100);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        /** Draw the repeated notice across the background. */
        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int width = getWidth();
            int height = getHeight();

            // Set the rotation angle
            float angle = -30; // Negative values rotate counterclockwise

            // Measure the text
            Rect textBounds = new Rect();
            String watermark = NOTICE;
            paint.getTextBounds(watermark, 0, watermark.length(), textBounds);
            int textWidth = textBounds.width();
            int textHeight = textBounds.height();
            if (textWidth <= 0 || textHeight <= 0) return;

            // Draw the notice at regular intervals
            for (float y = 0; y < height; y += textHeight * 4) {
                for (float x = 0; x < width; x += (float) (textWidth * 1.1)) {
                    // Save canvas state
                    canvas.save();
                    // Translate to the drawing point
                    canvas.translate(x, y);
                    // Rotate the canvas
                    canvas.rotate(angle);
                    // Draw the notice
                    canvas.drawText(watermark, 0, textHeight, paint);
                    // Restore canvas state
                    canvas.restore();
                }
            }
        }
    }
}
