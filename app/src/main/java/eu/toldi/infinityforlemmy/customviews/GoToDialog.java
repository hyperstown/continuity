package eu.toldi.infinityforlemmy.customviews;

import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity;
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity;
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity;
import eu.toldi.infinityforlemmy.adapters.SubredditAutocompleteRecyclerViewAdapter;
import eu.toldi.infinityforlemmy.composer.NameSearch;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.DialogGoToThingEditTextBinding;
import eu.toldi.infinityforlemmy.utils.TypedName;
import eu.toldi.infinityforlemmy.utils.Utils;

/** The dialogs that open a community or a user by name. */
public final class GoToDialog {

    private interface Opener {
        void open(String fullName);
    }

    private GoToDialog() {
    }

    public static void community(BaseActivity activity, CustomThemeWrapper theme, RetrofitHolder retrofit,
                                 String accessToken, boolean nsfw) {
        DialogGoToThingEditTextBinding binding = DialogGoToThingEditTextBinding.inflate(activity.getLayoutInflater());
        Opener opener = fullName -> activity.startActivity(ViewSubredditDetailActivity.intent(activity, fullName));
        AlertDialog dialog = show(activity, binding, R.string.go_to_community, opener);
        SubredditAutocompleteRecyclerViewAdapter suggestions = new SubredditAutocompleteRecyclerViewAdapter(activity, theme,
                community -> {
                    dialog.dismiss();
                    opener.open(community.getFullName());
                });
        binding.recyclerViewGoToThingEditText.setAdapter(suggestions);
        NameSearch.communities(nsfw, suggestions::setSubreddits)
                .attach(binding.textInputEditTextGoToThingEditText, retrofit, accessToken);
    }

    public static void user(BaseActivity activity) {
        show(activity, DialogGoToThingEditTextBinding.inflate(activity.getLayoutInflater()), R.string.go_to_user,
                fullName -> activity.startActivity(ViewUserDetailActivity.intent(activity, fullName)));
    }

    private static AlertDialog show(BaseActivity activity, DialogGoToThingEditTextBinding binding, int title, Opener opener) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                .setTitle(title)
                .setView(binding.getRoot())
                .setPositiveButton(R.string.ok, (view, which) -> open(activity, binding, opener))
                .setNegativeButton(R.string.cancel, null)
                .setOnDismissListener(view -> Utils.hideKeyboard(activity))
                .show();
        binding.textInputEditTextGoToThingEditText.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            dialog.dismiss();
            open(activity, binding, opener);
            return true;
        });
        binding.textInputEditTextGoToThingEditText.requestFocus();
        Utils.showKeyboard(activity, new Handler(), binding.textInputEditTextGoToThingEditText);
        return dialog;
    }

    /** Takes everything that {@link TypedName} knows; an address opens as a link. */
    private static void open(BaseActivity activity, DialogGoToThingEditTextBinding binding, Opener opener) {
        String text = binding.textInputEditTextGoToThingEditText.getText().toString().trim();
        if (text.contains("://")) {
            activity.startActivity(new Intent(activity, LinkResolverActivity.class).setData(Uri.parse(text)));
            return;
        }
        TypedName name = TypedName.read(text);
        if (name != null) {
            opener.open(name.getFullName());
        } else if (!text.isEmpty()) {
            Toast.makeText(activity, R.string.not_a_name, Toast.LENGTH_SHORT).show();
        }
    }
}
