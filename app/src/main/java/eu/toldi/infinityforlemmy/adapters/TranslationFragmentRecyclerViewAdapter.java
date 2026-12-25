package eu.toldi.infinityforlemmy.adapters;

import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;

import eu.toldi.infinityforlemmy.activities.BaseActivity;
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.databinding.ItemTranslationContributorBinding;
import eu.toldi.infinityforlemmy.settings.Translation;
import eu.toldi.infinityforlemmy.utils.ProjectLinks;

public class TranslationFragmentRecyclerViewAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private BaseActivity activity;
    private int primaryTextColor;
    private int secondaryTextColor;
    private ArrayList<Translation> translationContributors;

    public TranslationFragmentRecyclerViewAdapter(BaseActivity activity, CustomThemeWrapper customThemeWrapper) {
        this.activity = activity;
        primaryTextColor = customThemeWrapper.getPrimaryTextColor();
        secondaryTextColor = customThemeWrapper.getSecondaryTextColor();
        translationContributors = Translation.getTranslationContributors();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new TranslationContributorViewHolder(ItemTranslationContributorBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ItemTranslationContributorBinding row = ((TranslationContributorViewHolder) holder).binding;
        Translation translation = translationContributors.get(position);
        if (translation.flagDrawableId < 0) {
            row.countryFlagImageViewItemTranslationContributor.setImageDrawable(null);
        } else {
            row.countryFlagImageViewItemTranslationContributor.setImageResource(translation.flagDrawableId);
        }
        row.languageNameTextViewItemTranslationContributor.setText(translation.language);
        row.contributorNamesTextViewItemTranslationContributor.setText(translation.contributors);
    }

    @Override
    public int getItemCount() {
        return translationContributors.size();
    }

    class TranslationContributorViewHolder extends RecyclerView.ViewHolder {

        private final ItemTranslationContributorBinding binding;

        TranslationContributorViewHolder(ItemTranslationContributorBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            if (activity.typeface != null) {
                binding.languageNameTextViewItemTranslationContributor.setTypeface(activity.typeface);
                binding.contributorNamesTextViewItemTranslationContributor.setTypeface(activity.typeface);
            }

            binding.languageNameTextViewItemTranslationContributor.setTextColor(primaryTextColor);
            binding.contributorNamesTextViewItemTranslationContributor.setTextColor(secondaryTextColor);

            itemView.setOnClickListener(view -> {
                Intent intent = new Intent(activity, LinkResolverActivity.class);
                intent.setData(Uri.parse(ProjectLinks.REPOSITORY));
                activity.startActivity(intent);
            });
        }
    }
}
