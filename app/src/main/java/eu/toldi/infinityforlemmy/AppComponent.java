package eu.toldi.infinityforlemmy;

import android.app.Application;

import org.jetbrains.annotations.NotNull;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;
import eu.toldi.infinityforlemmy.account.AccountGate;
import eu.toldi.infinityforlemmy.activities.AccountListActivity;
import eu.toldi.infinityforlemmy.activities.BlockedThingListingActivity;
import eu.toldi.infinityforlemmy.activities.EditGroupActivity;
import eu.toldi.infinityforlemmy.activities.AccountSettingsActivity;
import eu.toldi.infinityforlemmy.activities.CommunityBrowserActivity;
import eu.toldi.infinityforlemmy.activities.CommunityEditorActivity;
import eu.toldi.infinityforlemmy.activities.UploadedMediaActivity;
import eu.toldi.infinityforlemmy.activities.FilteredPostsActivity;
import eu.toldi.infinityforlemmy.activities.FiltersActivity;
import eu.toldi.infinityforlemmy.activities.InstanceInfoActivity;
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity;
import eu.toldi.infinityforlemmy.activities.LoginActivity;
import eu.toldi.infinityforlemmy.activities.MainActivity;
import eu.toldi.infinityforlemmy.activities.GroupSelectionActivity;
import eu.toldi.infinityforlemmy.activities.SearchResultActivity;
import eu.toldi.infinityforlemmy.activities.SettingsActivity;
import eu.toldi.infinityforlemmy.activities.CommunityPickerActivity;
import eu.toldi.infinityforlemmy.activities.ComposeCommentActivity;
import eu.toldi.infinityforlemmy.activities.ComposeMessageActivity;
import eu.toldi.infinityforlemmy.activities.ComposePostActivity;
import eu.toldi.infinityforlemmy.activities.ConversationActivity;
import eu.toldi.infinityforlemmy.activities.EditFilterActivity;
import eu.toldi.infinityforlemmy.activities.EditThemeActivity;
import eu.toldi.infinityforlemmy.activities.FetchRandomSubredditOrPostActivity;
import eu.toldi.infinityforlemmy.activities.SubredditSelectionActivity;
import eu.toldi.infinityforlemmy.activities.SubscribedThingListingActivity;
import eu.toldi.infinityforlemmy.activities.GroupActivity;
import eu.toldi.infinityforlemmy.activities.InboxActivity;
import eu.toldi.infinityforlemmy.activities.LinkedInstancesActivity;
import eu.toldi.infinityforlemmy.activities.LockScreenActivity;
import eu.toldi.infinityforlemmy.activities.MarkdownActivity;
import eu.toldi.infinityforlemmy.activities.MediaActivity;
import eu.toldi.infinityforlemmy.activities.SearchActivity;
import eu.toldi.infinityforlemmy.activities.SearchPickerActivity;
import eu.toldi.infinityforlemmy.activities.SuicidePreventionActivity;
import eu.toldi.infinityforlemmy.activities.ThemePreviewActivity;
import eu.toldi.infinityforlemmy.activities.ThemesActivity;
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity;
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity;
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity;
import eu.toldi.infinityforlemmy.activities.WebViewActivity;
import eu.toldi.infinityforlemmy.bottomsheetfragments.AccountChooserBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.MessageColorsBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.ShareImageBottomSheetFragment;
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment;
import eu.toldi.infinityforlemmy.comment.CommentActions;
import eu.toldi.infinityforlemmy.font.OwnFonts;
import eu.toldi.infinityforlemmy.fragments.BlockListFragment;
import eu.toldi.infinityforlemmy.fragments.CommentsListingFragment;
import eu.toldi.infinityforlemmy.fragments.GroupListingFragment;
import eu.toldi.infinityforlemmy.fragments.CommunityPickerFragment;
import eu.toldi.infinityforlemmy.fragments.ConversationsFragment;
import eu.toldi.infinityforlemmy.fragments.InboxFragment;
import eu.toldi.infinityforlemmy.fragments.InstanceListFragment;
import eu.toldi.infinityforlemmy.fragments.PictureFragment;
import eu.toldi.infinityforlemmy.fragments.PostFragment;
import eu.toldi.infinityforlemmy.fragments.PostPageFragment;
import eu.toldi.infinityforlemmy.fragments.SidebarFragment;
import eu.toldi.infinityforlemmy.fragments.SubredditListingFragment;
import eu.toldi.infinityforlemmy.fragments.SubscribedSubredditsListingFragment;
import eu.toldi.infinityforlemmy.fragments.UserListingFragment;
import eu.toldi.infinityforlemmy.inbox.ConversationModel;
import eu.toldi.infinityforlemmy.inbox.MessageActions;
import eu.toldi.infinityforlemmy.inbox.ReadMarker;
import eu.toldi.infinityforlemmy.media.DownloadWorker;
import eu.toldi.infinityforlemmy.media.MediaModel;
import eu.toldi.infinityforlemmy.media.PictureActions;
import eu.toldi.infinityforlemmy.media.VideoModel;
import eu.toldi.infinityforlemmy.post.PostActions;
import eu.toldi.infinityforlemmy.post.PostPageModel;
import eu.toldi.infinityforlemmy.settings.AdvancedPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.CommentPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.CrashReportsFragment;
import eu.toldi.infinityforlemmy.settings.CustomizeBottomAppBarFragment;
import eu.toldi.infinityforlemmy.settings.CustomizeMainPageTabsFragment;
import eu.toldi.infinityforlemmy.settings.DownloadLocationPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.FontPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.GesturesAndButtonsPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.MainPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.NamePreferenceFragment;
import eu.toldi.infinityforlemmy.settings.NotificationPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.NsfwPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.PostHistoryPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.SecurityPreferenceFragment;
import eu.toldi.infinityforlemmy.settings.ThemePreferenceFragment;
import eu.toldi.infinityforlemmy.settings.TranslationFragment;

@Singleton
@Component(modules = {AppModule.class, NetworkModule.class, PostEnricherModule.class})
public interface AppComponent {
    /** For what all screens have in common, which nobody injects anything into. */
    OwnFonts fonts();

    void inject(MainActivity mainActivity);

    void inject(LoginActivity loginActivity);

    void inject(PostFragment postFragment);

    void inject(SubredditListingFragment subredditListingFragment);

    void inject(UserListingFragment userListingFragment);

    void inject(ViewPostDetailActivity viewPostDetailActivity);

    void inject(ViewSubredditDetailActivity viewSubredditDetailActivity);

    void inject(ViewUserDetailActivity viewUserDetailActivity);

    void inject(SubscribedThingListingActivity subscribedThingListingActivity);

    void inject(SubscribedSubredditsListingFragment subscribedSubredditsListingFragment);
    void inject(UrlMenuBottomSheetFragment urlMenuBottomSheetFragment);

    void inject(ShareImageBottomSheetFragment shareImageBottomSheetFragment);

    void inject(CommentsListingFragment commentsListingFragment);

    void inject(FilteredPostsActivity filteredPostsActivity);

    void inject(SearchResultActivity searchResultActivity);

    void inject(SearchPickerActivity searchPickerActivity);

    void inject(SubredditSelectionActivity subredditSelectionActivity);

    void inject(PullNotificationWorker pullNotificationWorker);

    void inject(InboxActivity inboxActivity);

    void inject(eu.toldi.infinityforlemmy.activities.ModerationActivity moderationActivity);

    void inject(eu.toldi.infinityforlemmy.fragments.ModerationListFragment moderationListFragment);

    void inject(NotificationPreferenceFragment notificationPreferenceFragment);

    void inject(LinkResolverActivity linkResolverActivity);

    void inject(SearchActivity searchActivity);

    void inject(SettingsActivity settingsActivity);

    void inject(MainPreferenceFragment mainPreferenceFragment);

    void inject(AccountListActivity accountListActivity);

    void inject(GroupActivity groupActivity);

    void inject(GesturesAndButtonsPreferenceFragment gesturesAndButtonsPreferenceFragment);

    void inject(EditGroupActivity editGroupActivity);

    void inject(CommunityPickerActivity communityPickerActivity);

    void inject(ThemePreferenceFragment themePreferenceFragment);

    void inject(EditThemeActivity editThemeActivity);

    void inject(ThemesActivity themesActivity);

    void inject(SidebarFragment sidebarFragment);

    void inject(AdvancedPreferenceFragment advancedPreferenceFragment);

    void inject(ThemePreviewActivity themePreviewActivity);

    void inject(CommunityPickerFragment communityPickerFragment);

    void inject(GroupListingFragment groupListingFragment);

    void inject(InboxFragment inboxFragment);

    void inject(ConversationActivity conversationActivity);

    void inject(CustomizeMainPageTabsFragment customizeMainPageTabsFragment);

    void inject(DownloadLocationPreferenceFragment downloadLocationPreferenceFragment);

    void inject(ComposePostActivity composePostActivity);

    void inject(ComposeCommentActivity composeCommentActivity);

    void inject(ComposeMessageActivity composeMessageActivity);

    void inject(MarkdownActivity markdownActivity);

    void inject(SecurityPreferenceFragment securityPreferenceFragment);

    void inject(NsfwPreferenceFragment nsfwPreferenceFragment);

    void inject(CustomizeBottomAppBarFragment customizeBottomAppBarFragment);
    void inject(TranslationFragment translationFragment);

    void inject(FetchRandomSubredditOrPostActivity fetchRandomSubredditOrPostActivity);

    void inject(EditFilterActivity editFilterActivity);

    void inject(PostHistoryPreferenceFragment postHistoryPreferenceFragment);

    void inject(FiltersActivity filtersActivity);

    void inject(GroupSelectionActivity groupSelectionActivity);

    void inject(PostPageFragment postPageFragment);

    void inject(PostPageModel postPageModel);

    void inject(CommentActions commentActions);

    void inject(SuicidePreventionActivity suicidePreventionActivity);

    void inject(WebViewActivity webViewActivity);

    void inject(CrashReportsFragment crashReportsFragment);

    void inject(LockScreenActivity lockScreenActivity);
    void inject(Infinity infinity);


    void inject(AccountSettingsActivity accountSettingsActivity);

    void inject(CommunityEditorActivity communityEditorActivity);

    void inject(CommunityBrowserActivity communityBrowserActivity);

    void inject(UploadedMediaActivity uploadedMediaActivity);

    void inject(FontPreferenceFragment fontPreferenceFragment);

    void inject(NamePreferenceFragment namePreferenceFragment);

    void inject(CommentPreferenceFragment commentPreferenceFragment);
    void inject(AccountChooserBottomSheetFragment accountChooserBottomSheetFragment);

    void inject(MessageColorsBottomSheetFragment messageColorsBottomSheetFragment);

    void inject(BlockedThingListingActivity blockedThingListingActivity);

    void inject(BlockListFragment blockListFragment);

    void inject(LinkedInstancesActivity linkedInstancesActivity);

    void inject(InstanceListFragment instanceListFragment);

    void inject(ConversationsFragment conversationsFragment);

    void inject(ConversationModel conversationModel);

    void inject(MessageActions messageActions);

    void inject(ReadMarker readMarker);

    void inject(AccountGate accountGate);

    void inject(@NotNull InstanceInfoActivity instanceInfoActivity);

    void inject(PostActions postActions);

    void inject(MediaActivity mediaActivity);

    void inject(MediaModel mediaModel);

    void inject(VideoModel videoModel);

    void inject(PictureFragment pictureFragment);

    void inject(PictureActions pictureActions);

    void inject(DownloadWorker downloadWorker);

    @Component.Factory
    interface Factory {
        AppComponent create(@BindsInstance Application application);
    }
}
