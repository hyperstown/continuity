package eu.toldi.infinityforlemmy.activities;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.os.Bundle;
import android.text.Spanned;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;

import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.RetrofitHolder;
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.apis.LoadingViewModel;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.blocks.Blocks;
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed;
import eu.toldi.infinityforlemmy.customviews.slidr.Slidr;
import eu.toldi.infinityforlemmy.databinding.ActivityInstanceInfoBinding;
import eu.toldi.infinityforlemmy.markdown.MarkdownUtils;
import eu.toldi.infinityforlemmy.site.FetchSiteInfo;
import eu.toldi.infinityforlemmy.site.SiteInfo;
import eu.toldi.infinityforlemmy.site.SiteStatistics;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.Markwon;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.core.MarkwonTheme;
import io.noties.markwon.recycler.MarkwonAdapter;
import retrofit2.Retrofit;

/** What an instance says about itself: its administrators, its size and its sidebar. */
public class InstanceInfoActivity extends BaseActivity {
    private static final String EXTRA_DOMAIN = "instance_info_domain";
    private static final String EXTRA_ID = "instance_info_id";

    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;
    @Inject
    @Named("current_account")
    SharedPreferences mCurrentAccountSharedPreferences;
    @Inject
    CustomThemeWrapper mCustomThemeWrapper;
    @Inject
    @Named("no_oauth")
    RetrofitHolder mRetrofit;
    @Inject
    RedditDataRoomDatabase mRedditDataRoomDatabase;
    @Inject
    Executor mExecutor;

    private ActivityInstanceInfoBinding binding;
    private LoadingViewModel<SiteInfo> siteViewModel;
    private ThingListAdapter<BasicUserInfo> adminAdapter;
    private Markwon markwon;
    private MarkwonAdapter sidebarAdapter;
    /** Null for the instance that the app uses. */
    @Nullable
    private String domain;
    private boolean canBlock;
    private boolean isBlocked;

    /** @param id what the current instance calls it; needed to block it */
    public static Intent intent(Context context, String domain, int id) {
        return new Intent(context, InstanceInfoActivity.class).putExtra(EXTRA_DOMAIN, domain).putExtra(EXTRA_ID, id);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ((Infinity) getApplication()).getAppComponent().inject(this);
        setImmersiveModeNotApplicableBelowAndroid16();
        super.onCreate(savedInstanceState);
        binding = ActivityInstanceInfoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyEdgeToEdgeInsets(binding.getRoot(), binding.toolbarInstanceInfoActivity, false);
        applyCustomTheme();
        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.SWIPE_RIGHT_TO_GO_BACK, true)) {
            mSliderPanel = Slidr.attach(this);
        }

        domain = getIntent().getStringExtra(EXTRA_DOMAIN);
        setSupportActionBar(binding.toolbarInstanceInfoActivity);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        if (domain != null) {
            setTitle(domain);
        }

        adminAdapter = ThingListAdapter.people(this, mCustomThemeWrapper, mCustomThemeWrapper.getAdmin());
        binding.recyclerViewAdminsInstanceInfoActivity.setLayoutManager(new LinearLayoutManagerBugFixed(this));
        binding.recyclerViewAdminsInstanceInfoActivity.setAdapter(adminAdapter);
        createSidebar();
        observeBlock();

        Retrofit instance = domain == null ? mRetrofit.getRetrofit() : mRetrofit.forAccount("https://" + domain, null);
        siteViewModel = LoadingViewModel.of(this, mExecutor, listener -> FetchSiteInfo.fetchSiteInfo(instance, listener));
        siteViewModel.getData().observe(this, this::showSite);
        siteViewModel.getFailure().observe(this, this::showFailure);
        binding.errorTextViewInstanceInfoActivity.setOnClickListener(view -> siteViewModel.refresh());
    }

    private void createSidebar() {
        int textColor = mCustomThemeWrapper.getPostContentColor();
        markwon = MarkdownUtils.createTablesAdapterMarkwon(this, new AbstractMarkwonPlugin() {
            @Override
            public void beforeSetText(@NonNull TextView textView, @NonNull Spanned markdown) {
                if (contentTypeface != null) {
                    textView.setTypeface(contentTypeface);
                }
                textView.setTextColor(textColor);
                textView.setHighlightColor(Color.TRANSPARENT);
            }

            @Override
            public void configureConfiguration(@NonNull MarkwonConfiguration.Builder builder) {
                builder.linkResolver((view, link) -> startActivity(new Intent(InstanceInfoActivity.this,
                        LinkResolverActivity.class).setData(Uri.parse(link))));
            }

            @Override
            public void configureTheme(@NonNull MarkwonTheme.Builder builder) {
                builder.linkColor(mCustomThemeWrapper.getLinkColor());
            }
        }, Glide.with(getApplication()), (textView, url) -> {
            UrlMenuBottomSheetFragment.newInstance(url).show(getSupportFragmentManager(), null);
            return true;
        }, mSharedPreferences.getBoolean(SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW, false));
        sidebarAdapter = MarkdownUtils.createTablesAdapter();
        binding.markdownRecyclerViewInstanceInfoActivity.setLayoutManager(new LinearLayoutManagerBugFixed(this));
        binding.markdownRecyclerViewInstanceInfoActivity.setAdapter(sidebarAdapter);
    }

    private void showSite(SiteInfo site) {
        binding.loadingLayoutInstanceInfoActivity.setVisibility(View.GONE);
        setTitle(site.getName());
        if (site.getSidebar() != null) {
            sidebarAdapter.setMarkdown(markwon, site.getSidebar());
            // noinspection NotifyDataSetChanged
            sidebarAdapter.notifyDataSetChanged();
            binding.descriptionCardInstanceInfoActivity.setVisibility(View.VISIBLE);
        }
        if (!site.getAdmins().isEmpty()) {
            adminAdapter.show(site.getAdmins());
            binding.moderatorsCardInstanceInfoActivity.setVisibility(View.VISIBLE);
        }
        SiteStatistics statistics = site.getSiteStatistics();
        binding.registeredUserCountTextViewInstanceInfoActivity.setText(getString(R.string.user_number_detail, statistics.getUsers()));
        binding.communityCountInstanceInfoActivity.setText(getString(R.string.community_number_detail, statistics.getCommunities()));
        binding.postCountTextViewInstanceInfoActivity.setText(getString(R.string.post_count_detail, statistics.getPosts()));
        binding.commentCountTextViewInstanceInfoActivity.setText(getString(R.string.comment_count_detail, statistics.getComments()));
        binding.activeUserCountTextViewInstanceInfoActivity.setText(getString(R.string.active_users_number_detail, statistics.getUsers_active()));
        binding.statisticsCardInstanceInfoActivity.setVisibility(View.VISIBLE);
    }

    private void showFailure(@Nullable LoadFailure failure) {
        binding.progressBar.setVisibility(failure == null ? View.VISIBLE : View.GONE);
        binding.errorTextViewInstanceInfoActivity.setVisibility(failure == null ? View.GONE : View.VISIBLE);
        if (failure != null) {
            binding.errorTextViewInstanceInfoActivity.setText(failure.describe(this) + "\n"
                    + getString(R.string.load_instance_failed));
        }
    }

    private void observeBlock() {
        String accountName = mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null);
        canBlock = accountName != null && domain != null && getIntent().getIntExtra(EXTRA_ID, 0) > 0
                && !domain.equalsIgnoreCase(LemmyUtils.host(mRetrofit.getBaseURL()));
        if (canBlock) {
            mRedditDataRoomDatabase.blockDao().isBlocked(accountName, Block.Kind.INSTANCE, domain).observe(this, blocked -> {
                isBlocked = blocked;
                invalidateOptionsMenu();
            });
        }
    }

    private void setBlocked(boolean blocked) {
        SiteInfo site = siteViewModel.getData().getValue();
        Block block = new Block(mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "-"),
                Block.Kind.INSTANCE, getIntent().getIntExtra(EXTRA_ID, 0), site == null ? null : site.getName(), domain, null);
        Blocks.change(mRedditDataRoomDatabase, mRetrofit.getRetrofit(),
                mCurrentAccountSharedPreferences.getString(SharedPreferencesUtils.ACCESS_TOKEN, null), block, blocked, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Boolean isBlocked) {
                applySnackBarTheme(Snackbar.make(binding.getRoot(),
                        Blocks.describe(InstanceInfoActivity.this, Block.Kind.INSTANCE, isBlocked, null), Snackbar.LENGTH_LONG))
                        .setAction(R.string.undo, view -> setBlocked(!isBlocked)).show();
            }

            @Override
            public void onFailure(LoadFailure failure) {
                applySnackBarTheme(Snackbar.make(binding.getRoot(),
                        Blocks.describe(InstanceInfoActivity.this, Block.Kind.INSTANCE, blocked, failure), Snackbar.LENGTH_LONG)).show();
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.instance_info_activity, menu);
        applyMenuItemTheme(menu);
        menu.findItem(R.id.action_block_instance_info).setVisible(canBlock && !isBlocked);
        menu.findItem(R.id.action_unblock_instance_info).setVisible(canBlock && isBlocked);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        } else if (item.getItemId() == R.id.action_block_instance_info) {
            setBlocked(true);
            return true;
        } else if (item.getItemId() == R.id.action_unblock_instance_info) {
            setBlocked(false);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected SharedPreferences getDefaultSharedPreferences() {
        return mSharedPreferences;
    }

    @Override
    protected CustomThemeWrapper getCustomThemeWrapper() {
        return mCustomThemeWrapper;
    }

    @Override
    protected void applyCustomTheme() {
        binding.getRoot().setBackgroundColor(mCustomThemeWrapper.getBackgroundColor());
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbarLayoutInstanceInfoActivity, null,
                binding.toolbarInstanceInfoActivity);
        // The navigation bar is transparent otherwise.
        getWindow().setNavigationBarColor(mCustomThemeWrapper.getBackgroundColor());
        for (MaterialCardView card : new MaterialCardView[]{binding.statisticsCardInstanceInfoActivity,
                binding.descriptionCardInstanceInfoActivity, binding.moderatorsCardInstanceInfoActivity}) {
            card.setCardBackgroundColor(mCustomThemeWrapper.getCardViewBackgroundColor());
        }
        int textColor = mCustomThemeWrapper.getPrimaryTextColor();
        for (ImageView icon : new ImageView[]{binding.registeredUserCountImageViewInstanceInfoActivity,
                binding.communitiesIconImageViewInstanceInfoActivity, binding.postCountImageViewInstanceInfoActivity,
                binding.commentCountImageViewInstanceInfoActivity, binding.activeUserCountImageViewInstanceInfoActivity}) {
            icon.setColorFilter(textColor, PorterDuff.Mode.SRC_IN);
        }
        for (TextView text : new TextView[]{binding.registeredUserCountTextViewInstanceInfoActivity,
                binding.communityCountInstanceInfoActivity, binding.postCountTextViewInstanceInfoActivity,
                binding.commentCountTextViewInstanceInfoActivity, binding.activeUserCountTextViewInstanceInfoActivity,
                binding.moderatorsTextViewInstanceInfoActivity, binding.errorTextViewInstanceInfoActivity}) {
            text.setTextColor(textColor);
            if (typeface != null) {
                text.setTypeface(typeface);
            }
        }
    }
}
