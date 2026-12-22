package eu.toldi.infinityforlemmy.settings;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.MenuItemCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.crazylegend.crashyreporter.CrashyReporter;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

import javax.inject.Inject;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity;
import eu.toldi.infinityforlemmy.activities.SettingsActivity;
import eu.toldi.infinityforlemmy.adapters.CrashReportsRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.utils.CrashReport;
import eu.toldi.infinityforlemmy.utils.Utils;

public class CrashReportsFragment extends Fragment {
    private static final String REPORTS_FILE_NAME = "continuity-crash-reports.txt";

    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    Executor mExecutor;
    private SettingsActivity activity;
    private RecyclerView recyclerView;
    // Newest first.
    private List<CrashReport> crashReports = Collections.emptyList();
    private final ActivityResultLauncher<String> saveReports =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), this::saveReportsTo);

    public CrashReportsFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        recyclerView = (RecyclerView) inflater.inflate(R.layout.fragment_crash_reports, container, false);

        if (activity.isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            ViewCompat.setOnApplyWindowInsetsListener(recyclerView, new OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                    Insets allInsets = Utils.getInsets(insets, false, activity.isForcedImmersiveInterface());
                    recyclerView.setPadding(allInsets.left, 0, allInsets.right, allInsets.bottom);
                    return WindowInsetsCompat.CONSUMED;
                }
            });
        }

        ((Infinity) activity.getApplication()).getAppComponent().inject(this);

        setHasOptionsMenu(true);

        showReports();

        recyclerView.setBackgroundColor(activity.customThemeWrapper.getBackgroundColor());

        return recyclerView;
    }

    private void showReports() {
        crashReports = readReports();
        List<String> items = new ArrayList<>();
        for (CrashReport report : crashReports) {
            items.add(report.toString());
        }
        if (items.isEmpty()) {
            items.add(getString(R.string.no_crash_reports));
        }
        recyclerView.setAdapter(new CrashReportsRecyclerViewAdapter(activity, items));
    }

    private static List<CrashReport> readReports() {
        List<File> logs = CrashyReporter.INSTANCE.getLogFiles();
        if (logs == null) {
            return Collections.emptyList();
        }
        logs = new ArrayList<>(logs);
        Collections.sort(logs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        List<CrashReport> reports = new ArrayList<>();
        for (File log : logs) {
            try {
                reports.add(CrashReport.parse(log.getName(), FileUtils.readFileToString(log, StandardCharsets.UTF_8),
                        Build.MANUFACTURER + " " + Build.MODEL));
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return reports;
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.crash_reports_fragment, menu);
        applyMenuItemTheme(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.action_delete_logs_crash_reports_fragment) {
            CrashyReporter.INSTANCE.purgeLogs();
            showReports();
            Toast.makeText(activity, R.string.crash_reports_deleted, Toast.LENGTH_SHORT).show();
            return true;
        } else if (itemId != R.id.action_save_crash_reports_fragment && itemId != R.id.action_share_crash_reports_fragment
                && itemId != R.id.action_report_crash_reports_fragment) {
            return false;
        }
        if (crashReports.isEmpty()) {
            Toast.makeText(activity, R.string.no_crash_reports, Toast.LENGTH_SHORT).show();
            return true;
        }
        try {
            if (itemId == R.id.action_save_crash_reports_fragment) {
                saveReports.launch(REPORTS_FILE_NAME);
            } else if (itemId == R.id.action_share_crash_reports_fragment) {
                shareReports();
            } else {
                // The newest crash, filled in for the user to complete and send in the browser.
                Intent intent = new Intent(activity, LinkResolverActivity.class);
                intent.setData(Uri.parse(crashReports.get(0).issueUrl()));
                startActivity(intent);
            }
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.no_app, Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private String reportsAsText() {
        StringBuilder text = new StringBuilder();
        for (CrashReport report : crashReports) {
            text.append(report).append('\n');
        }
        return text.toString();
    }

    private void saveReportsTo(@Nullable Uri destination) {
        if (destination == null) {
            return;
        }
        // The app may have been restarted while the file picker was open.
        if (crashReports.isEmpty()) {
            crashReports = readReports();
        }
        String text = reportsAsText();
        ContentResolver contentResolver = requireContext().getApplicationContext().getContentResolver();
        Handler handler = new Handler(Looper.getMainLooper());
        mExecutor.execute(() -> {
            boolean saved;
            try (OutputStream output = contentResolver.openOutputStream(destination)) {
                if (output == null) {
                    throw new IOException("Could not open the file.");
                }
                output.write(text.getBytes(StandardCharsets.UTF_8));
                saved = true;
            } catch (IOException | SecurityException e) {
                e.printStackTrace();
                saved = false;
            }
            int message = saved ? R.string.crash_reports_saved : R.string.crash_reports_save_failed;
            handler.post(() -> {
                if (isAdded()) {
                    Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void shareReports() {
        File file = new File(activity.getCacheDir(), REPORTS_FILE_NAME);
        try {
            FileUtils.writeStringToFile(file, reportsAsText(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Toast.makeText(activity, R.string.crash_reports_save_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, REPORTS_FILE_NAME);
        intent.putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", file));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, getString(R.string.share)));
    }

    @SuppressLint("RestrictedApi")
    protected boolean applyMenuItemTheme(Menu menu) {
        if (mCustomThemeWrapper != null) {
            int size = Math.min(menu.size(), 2);
            for (int i = 0; i < size; i++) {
                MenuItem item = menu.getItem(i);
                if (((MenuItemImpl) item).requestsActionButton()) {
                    MenuItemCompat.setIconTintList(item, ColorStateList
                            .valueOf(mCustomThemeWrapper.getToolbarPrimaryTextAndIconColor()));
                }
                Utils.setTitleWithCustomFontToMenuItem(activity.typeface, item, null);
            }
        }
        return true;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        activity = (SettingsActivity) context;
    }
}
