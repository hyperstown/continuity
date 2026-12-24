package eu.toldi.infinityforlemmy.customviews;

import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import eu.toldi.infinityforlemmy.R;

/** What slides in from below: at once as high as its contents, also in landscape, where only its top would be visible otherwise. */
public class LandscapeExpandedRoundedBottomSheetDialogFragment extends BottomSheetDialogFragment {
    @Override
    public int getTheme() {
        return R.style.SheetTheme;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // Room for the round corners. The padding of the sheet itself belongs to the system bars.
        view.setPadding(view.getPaddingLeft(), view.getPaddingTop() + getResources().getDimensionPixelSize(R.dimen.sheet_top),
                view.getPaddingRight(), view.getPaddingBottom());
    }

    @Override
    public void onStart() {
        super.onStart();
        BottomSheetBehavior<View> behavior = BottomSheetBehavior.from((View) requireView().getParent());
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setSkipCollapsed(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // The sheet is the background of the buttons, they need no other.
            requireDialog().getWindow().setNavigationBarContrastEnforced(false);
        }
    }
}
