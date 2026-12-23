package eu.toldi.infinityforlemmy.customviews;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStoreOwner;

import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.utils.Utils;

/** A search field in a toolbar that filters the lists of its screen. A menu item opens it, the back button closes it. */
public final class ToolbarSearch {

    /** What is typed, for the screen and its fragments. */
    public static final class Query extends ViewModel {
        private final MutableLiveData<String> text = new MutableLiveData<>("");
    }

    private final BaseActivity activity;
    private final EditText field;
    private final OnBackPressedCallback closeOnBack = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            close();
        }
    };
    @Nullable
    private MenuItem item;

    public ToolbarSearch(BaseActivity activity, EditText field) {
        this.activity = activity;
        this.field = field;
        activity.getOnBackPressedDispatcher().addCallback(activity, closeOnBack);
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                if (text.length() > 0 && !isOpen()) {
                    // The text came back after the screen was turned. A hidden field must not filter anything.
                    setOpen(true);
                }
                new ViewModelProvider(activity).get(Query.class).text.setValue(text.toString());
            }
        });
    }

    /** What is typed in the search field of a screen; empty while there is none. */
    public static LiveData<String> query(ViewModelStoreOwner screen) {
        return new ViewModelProvider(screen).get(Query.class).text;
    }

    /** To be called whenever the menu is made. */
    public void setMenuItem(@Nullable MenuItem item) {
        this.item = item;
        setOpen(isOpen());
    }

    public void open() {
        setOpen(true);
        field.requestFocus();
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        keyboard.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
    }

    /** Returns false if the field was not open. */
    public boolean close() {
        if (!isOpen()) {
            return false;
        }
        Utils.hideKeyboard(activity);
        field.setText("");
        setOpen(false);
        return true;
    }

    private boolean isOpen() {
        return field.getVisibility() == View.VISIBLE;
    }

    private void setOpen(boolean open) {
        field.setVisibility(open ? View.VISIBLE : View.GONE);
        closeOnBack.setEnabled(open);
        if (item != null) {
            item.setVisible(!open);
        }
    }
}
