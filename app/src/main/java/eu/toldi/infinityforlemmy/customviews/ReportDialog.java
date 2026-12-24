package eu.toldi.infinityforlemmy.customviews;

import android.view.LayoutInflater;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.DialogReportBinding;
import retrofit2.Call;

/** Asks why something should be reported and sends the report. */
public final class ReportDialog {

    public interface Report {
        Call<String> withReason(String reason);
    }

    private ReportDialog() {
    }

    /** For a report that goes to the moderators, as users expect. */
    public static void show(BaseActivity activity, CustomThemeWrapper theme, int title, Report report) {
        show(activity, theme, title, 0, report);
    }

    /** @param explanation says who will read the report, or 0 */
    public static void show(BaseActivity activity, CustomThemeWrapper theme, int title, int explanation, Report report) {
        DialogReportBinding binding = DialogReportBinding.inflate(LayoutInflater.from(activity));
        EditText reasonEditText = binding.reasonEditText;
        reasonEditText.setTextColor(theme.getPrimaryTextColor());
        reasonEditText.setHintTextColor(theme.getSecondaryTextColor());
        if (activity.typeface != null) {
            reasonEditText.setTypeface(activity.typeface);
        }
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                .setTitle(title)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.send_report, null);
        if (explanation != 0) {
            builder.setMessage(explanation);
        }
        AlertDialog dialog = builder.show();
        // Set here, so that a missing reason does not close the dialog.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String reason = reasonEditText.getText().toString().trim();
            if (reason.isEmpty()) {
                reasonEditText.setError(activity.getString(R.string.report_reason_missing));
                return;
            }
            dialog.dismiss();
            ApiCall.start(report.withReason(reason), body -> body, new ApiCall.Listener<>() {
                @Override
                public void onSuccess(String body) {
                    Toast.makeText(activity.getApplicationContext(), R.string.report_successful, Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onFailure(LoadFailure failure) {
                    Toast.makeText(activity.getApplicationContext(), activity.getString(R.string.report_failed) + "\n"
                            + failure.describe(activity), Toast.LENGTH_LONG).show();
                }
            });
        });
    }
}
