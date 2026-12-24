package eu.toldi.infinityforlemmy.utils;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.Nullable;
import eu.toldi.infinityforlemmy.user.MyUserInfo;

import java.util.Collections;
import java.util.Objects;

/**
 * Created by alex on 2/23/18.
 */

public class SharedPreferencesUtils {
    public static final String ENABLE_NOTIFICATION_KEY = "enable_notification";
    public static final String NOTIFICATION_INTERVAL_KEY = "notificaiton_interval";
    public static final String LAZY_MODE_INTERVAL_KEY = "lazy_mode_interval";
    public static final String THEME_KEY = "theme";
    public static final String ICON_FOREGROUND_KEY = "icon_foreground";
    public static final String ICON_BACKGROUND_KEY = "icon_background";
    public static final String ERROR_IMAGE_KEY = "error_image";
    public static final String GILDED_ICON_KEY = "gilded_icon";
    public static final String CROSSPOST_ICON_KEY = "crosspost_icon";
    public static final String THUMBTACK_ICON_KEY = "thumbtack_icon";
    public static final String BEST_ROCKET_ICON_KEY = "best_rocket_icon";
    public static final String MATERIAL_ICONS_KEY = "material_icons";
    public static final String OPEN_SOURCE_KEY = "open_source";
    public static final String REPORT_ISSUE_KEY = "report_issue";
    public static final String SHARE_KEY = "share";
    public static final String PRIVACY_POLICY_KEY = "privacy_policy";
    public static final String VERSION_KEY = "version";
    public static final String FONT_SIZE_KEY = "font_size";
    public static final String TITLE_FONT_SIZE_KEY = "title_font_size";
    public static final String CONTENT_FONT_SIZE_KEY = "content_font_size";
    public static final String FONT_FAMILY_KEY = "font_family";
    public static final String TITLE_FONT_FAMILY_KEY = "title_font_family";
    public static final String CONTENT_FONT_FAMILY_KEY = "content_font_family";
    public static final String AMOLED_DARK_KEY = "amoled_dark";
    public static final String IMMERSIVE_INTERFACE_ENTRY_KEY = "immersive_interface_entry";
    public static final String IMMERSIVE_INTERFACE_KEY = "immersive_interface";
    public static final String DISABLE_IMMERSIVE_INTERFACE_IN_LANDSCAPE_MODE = "disable_immersive_interface_in_landscape_mode";
    public static final String BOTTOM_APP_BAR_KEY = "bottom_app_bar";
    public static final String UPVOTE_ON_SAVE = "upvote_on_save";
    public static final String HIGHLIGHT_NEW_COMMENTS = "highlight_new_comments";
    public static final String COMMENT_IMAGES_AS_LINKS = "comment_images_as_links";
    public static final String PROXY_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.proxy";
    public static final String PROXY_ENABLED = "proxy_enabled";
    public static final String PROXY_TYPE = "proxy_type";
    public static final String PROXY_HOSTNAME = "proxy_hostname";
    public static final String PROXY_PORT = "proxy_port";
    public static final String VOTE_BUTTONS_ON_THE_RIGHT_KEY = "vote_buttons_on_the_right";
    public static final String SHOW_AVATAR_ON_THE_RIGHT = "show_avatar_on_the_right";
    public static final String DEFAULT_SEARCH_RESULT_TAB = "default_search_result_tab";
    public static final String CUSTOM_FONT_FAMILY_KEY = "custom_font_family";
    public static final String CUSTOM_TITLE_FONT_FAMILY_KEY = "custom_title_font_family";
    public static final String CUSTOM_CONTENT_FONT_FAMILY_KEY = "custom_content_font_family";
    public static final String REDDIT_USER_AGREEMENT_KEY = "reddit_user_agreement";
    public static final String HIDE_FAB_IN_POST_FEED = "hide_fab_in_post_feed";

    public static final String USE_CIRCULAR_FAB = "use_circular_fab";

    public static final String POST_SEPARATE_UP_AND_DOWN_VOTES = "post_separate_down_and_up_votes";

    public static final String POST_DETAIL_SEPARATE_UP_AND_DOWN_VOTES = "post_detail_separate_down_and_up_votes";

    public static final String COMMENT_SEPARATE_UP_AND_DOWN_VOTES = "comment_separate_down_and_up_votes";

    public static final String POST_DISPLAY_NAME_INSTEAD_OF_USERNAME = "post_display_name_instead_of_user_name";

    public static final String COMMENT_DISPLAY_NAME_INSTEAD_OF_USERNAME = "comment_display_name_instead_of_user_name";
    public static final String COMMENT_HIDE_USER_INSTANCE = "comment_hide_user_instance";

    public static final String POST_DETAIL_DISPLAY_NAME_INSTEAD_OF_USERNAME = "post_detail_display_name_instead_of_user_name";

    public static final String SORT_TYPE_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.sort_type";
    public static final String SORT_TYPE_BEST_POST = "sort_type_best_post";
    public static final String SORT_TYPE_SEARCH_POST = "sort_type_search_post";
    public static final String SORT_TYPE_SUBREDDIT_POST_BASE = "sort_type_subreddit_post_";
    public static final String SORT_TYPE_MULTI_REDDIT_POST_BASE = "sort_type_multi_reddit_post_";
    public static final String SORT_TYPE_USER_POST_BASE = "sort_type_user_post_";
    public static final String SORT_TYPE_USER_COMMENT = "sort_type_user_comment";
    public static final String SORT_TYPE_SEARCH_COMMENT = "sort_type_search_comment";
    public static final String INBOX_UNREAD_ONLY = "inbox_unread_only";
    public static final String SORT_TYPE_SEARCH_SUBREDDIT = "sort_type_search_subreddit";
    public static final String SORT_TYPE_SEARCH_USER = "sort_type_search_user";
    public static final String SORT_TYPE_POST_COMMENT = "sort_type_post_comment";

    public static final String POST_LAYOUT_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.post_layout";
    public static final String POST_LAYOUT_FRONT_PAGE_POST = "post_layout_best_post";
    public static final String POST_LAYOUT_SUBREDDIT_POST_BASE = "post_layout_subreddit_post_";
    public static final String POST_LAYOUT_MULTI_REDDIT_POST_BASE = "post_layout_multi_reddit_post_";
    public static final String POST_LAYOUT_USER_POST_BASE = "post_layout_user_post_";
    public static final String POST_LAYOUT_SEARCH_POST = "post_layout_search_post";
    public static final int POST_LAYOUT_CARD = 0;
    public static final int POST_LAYOUT_COMPACT = 1;
    public static final int POST_LAYOUT_GALLERY = 2;
    public static final int POST_LAYOUT_CARD_2 = 3;
    public static final int POST_LAYOUT_CARD_3 = 4;

    public static final String PULL_NOTIFICATION_TIME = "pull_notification_time";
    public static final String SHOW_ELAPSED_TIME_KEY = "show_elapsed_time";
    public static final String TIME_FORMAT_KEY = "time_format";
    public static final String TIME_FORMAT_DEFAULT_VALUE = "MMM d, yyyy, HH:mm";
    public static final String DEFAULT_POST_LAYOUT_KEY = "default_post_layout";
    public static final String SHOW_DIVIDER_IN_COMPACT_LAYOUT = "show_divider_in_compact_layout";
    public static final String SHOW_THUMBNAIL_ON_THE_LEFT_IN_COMPACT_LAYOUT = "show_thumbnail_on_the_left_in_compact_layout";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT = "number_of_columns_in_post_feed_portrait";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE = "number_of_columns_in_post_feed_landscape";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_UNFOLDED = "number_of_columns_in_post_feed_portrait_unfolded";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_UNFOLDED = "number_of_columns_in_post_feed_landscape_unfolded";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_COMPACT_LAYOUT = "number_of_columns_in_post_feed_portrait_compact_layout";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_COMPACT_LAYOUT = "number_of_columns_in_post_feed_landscape_compact_layout";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_GALLERY_LAYOUT = "number_of_columns_in_post_feed_portrait_gallery_layout";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_GALLERY_LAYOUT = "number_of_columns_in_post_feed_landscape_gallery_layout";
    public static final String SWIPE_RIGHT_TO_GO_BACK = "swipe_to_go_back_from_post_detail";
    public static final String SWIPE_VERTICALLY_TO_GO_BACK_FROM_MEDIA = "swipe_vertically_to_go_back_from_media";
    public static final String VOLUME_KEYS_NAVIGATE_COMMENTS = "volume_keys_navigate_comments";
    public static final String VOLUME_KEYS_NAVIGATE_POSTS = "volume_keys_navigate_posts";
    public static final String MUTE_VIDEO = "mute_video";
    public static final String LINK_HANDLER = "link_handler";
    public static final String VIDEO_AUTOPLAY = "video_autoplay";
    public static final String VIDEO_AUTOPLAY_VALUE_ALWAYS_ON = "2";
    public static final String VIDEO_AUTOPLAY_VALUE_ON_WIFI = "1";
    public static final String VIDEO_AUTOPLAY_VALUE_NEVER = "0";
    public static final String MUTE_AUTOPLAYING_VIDEOS = "mute_autoplaying_videos";
    public static final String AUTOPLAY_NSFW_VIDEOS = "autoplay_nsfw_videos";
    public static final String LOCK_JUMP_TO_NEXT_TOP_LEVEL_COMMENT_BUTTON = "lock_jump_to_next_top_level_comment_button";
    public static final String SWAP_TAP_AND_LONG_COMMENTS = "swap_tap_and_long_in_comments";
    public static final String SWIPE_UP_TO_HIDE_JUMP_TO_NEXT_TOP_LEVEL_COMMENT_BUTTON = "swipe_up_to_hide_jump_to_next_top_level_comments_button";
    public static final String SHOW_TOP_LEVEL_COMMENTS_FIRST = "show_top_level_comments_first";
    public static final String MAIN_PAGE_BACK_BUTTON_ACTION = "main_page_back_button_action";
    public static final int MAIN_PAGE_BACK_BUTTON_ACTION_CONFIRM_EXIT = 1;
    public static final int MAIN_PAGE_BACK_BUTTON_ACTION_OPEN_NAVIGATION_DRAWER = 2;
    public static final String LOCK_BOTTOM_APP_BAR = "lock_bottom_app_bar";
    public static final String COMMENT_TOOLBAR_HIDDEN = "comment_toolbar_hidden";
    public static final String COMMENT_TOOLBAR_HIDE_ON_CLICK = "comment_toolbar_hide_on_click";
    public static final String FULLY_COLLAPSE_COMMENT = "fully_collapse_comment";
    public static final String SHOW_COMMENT_DIVIDER = "show_comment_divider";
    public static final String SHOW_ABSOLUTE_NUMBER_OF_VOTES = "show_absolute_number_of_votes";
    public static final String CUSTOMIZE_LIGHT_THEME = "customize_light_theme";
    public static final String CUSTOMIZE_DARK_THEME = "customize_dark_theme";
    public static final String CUSTOMIZE_AMOLED_THEME = "customize_amoled_theme";
    public static final String MANAGE_THEMES = "manage_themes";
    public static final String DELETE_ALL_SUBREDDITS_DATA_IN_DATABASE = "delete_all_subreddits_data_in_database";
    public static final String DELETE_ALL_USERS_DATA_IN_DATABASE = "delete_all_users_data_in_database";
    public static final String DELETE_ALL_SORT_TYPE_DATA_IN_DATABASE = "delete_all_sort_type_data_in_database";
    public static final String DELETE_ALL_POST_LAYOUT_DATA_IN_DATABASE = "delete_all_post_layout_data_in_database";
    public static final String DELETE_ALL_THEMES_IN_DATABASE = "delete_all_themes_in_database";
    public static final String RESET_ALL_SETTINGS = "reset_all_settings";
    public static final String IMAGE_DOWNLOAD_LOCATION = "image_download_location";
    public static final String GIF_DOWNLOAD_LOCATION = "gif_download_location";
    public static final String VIDEO_DOWNLOAD_LOCATION = "video_download_location";
    public static final String SEPARATE_FOLDER_FOR_EACH_SUBREDDIT = "separate_folder_for_each_subreddit";
    public static final String SAVE_NSFW_MEDIA_IN_DIFFERENT_FOLDER = "save_nsfw_media_in_different_folder";
    public static final String NSFW_DOWNLOAD_LOCATION = "nsfw_download_location";
    public static final String VIBRATE_WHEN_ACTION_TRIGGERED = "vibrate_when_action_triggered";
    public static final String DISABLE_SWIPING_BETWEEN_TABS = "disable_swiping_between_tabs";
    public static final String ENABLE_SWIPE_ACTION = "enable_swipe_action";
    public static final String SWIPE_ACTION_THRESHOLD = "swipe_action_threshold";
    public static final String PULL_TO_REFRESH = "pull_to_refresh";
    public static final String LONG_PRESS_TO_HIDE_TOOLBAR_IN_COMPACT_LAYOUT = "long_press_to_hide_toolbar_in_compact_layout";
    public static final String POST_COMPACT_LAYOUT_TOOLBAR_HIDDEN_BY_DEFAULT = "post_compact_layout_toolbar_hidden_by_default";
    public static final String SECURITY = "security";
    public static final String START_AUTOPLAY_VISIBLE_AREA_OFFSET_PORTRAIT = "start_autoplay_visible_area_offset_portrait";
    public static final String START_AUTOPLAY_VISIBLE_AREA_OFFSET_LANDSCAPE = "start_autoplay_visible_area_offset_landscape";
    public static final String MUTE_NSFW_VIDEO = "mute_nsfw_video";
    public static final String VIDEO_PLAYER_IGNORE_NAV_BAR = "video_player_ignore_nav_bar";
    public static final String DATA_SAVING_MODE = "data_saving_mode";
    public static final String DATA_SAVING_MODE_OFF = "0";
    public static final String DATA_SAVING_MODE_ONLY_ON_CELLULAR_DATA = "1";
    public static final String DATA_SAVING_MODE_ALWAYS = "2";
    public static final String NATIONAL_FLAGS = "national_flags";
    public static final String UFO_CAPTURING_ANIMATION = "ufo_capturing_animation";
    public static final String DISABLE_IMAGE_PREVIEW = "disable_image_preview";

    /** Whether to load less at the moment. */
    public static boolean isSavingData(Context context, SharedPreferences settings) {
        String mode = settings.getString(DATA_SAVING_MODE, DATA_SAVING_MODE_OFF);
        return DATA_SAVING_MODE_ALWAYS.equals(mode) || DATA_SAVING_MODE_ONLY_ON_CELLULAR_DATA.equals(mode)
                && Utils.getConnectedNetwork(context) == Utils.NETWORK_TYPE_CELLULAR;
    }

    /** Whether the pictures in a text are only links to them. */
    public static boolean showsPicturesAsLinks(Context context, SharedPreferences settings) {
        return isSavingData(context, settings) && settings.getBoolean(DISABLE_IMAGE_PREVIEW, false);
    }

    public static final String SWIPE_LEFT_ACTION = "swipe_left_action";
    public static final String SWIPE_RIGHT_ACTION = "swipe_right_action";
    public static final int SWIPE_ACITON_UPVOTE = 0;
    public static final int SWIPE_ACITON_DOWNVOTE = 1;
    /** Hides a post in a feed, or collapses the replies of a comment. */
    public static final int SWIPE_ACITON_HIDE = 2;
    public static final String LANGUAGE = "language";
    public static final String LANGUAGE_DEFAULT_VALUE = "auto";

    public static final String ANONYMOUS_ACCOUNT_INSTANCE = "anonymous_account_instance";
    public static final String IMAGE_PROXY_FALLBACK = "image_proxy_fallback";
    public static final String ENABLE_SEARCH_HISTORY = "enable_search_history";
    public static final String POST_FILTER = "post_filter";
    public static final String ONLY_DISABLE_PREVIEW_IN_VIDEO_AND_GIF_POSTS = "only_disable_preview_in_video_and_gif_posts";
    public static final String COMMUNITY_COMMENT_SORT = "community_comment_sort";
    public static final String SAVE_SORT_TYPE = "save_sort_type";
    public static final String SUBREDDIT_DEFAULT_SORT_TYPE = "subreddit_default_sort_type";
    public static final String SUBREDDIT_DEFAULT_SORT_TIME = "subreddit_default_sort_time";
    public static final String USER_DEFAULT_SORT_TYPE = "user_default_sort_type";
    public static final String USER_DEFAULT_SORT_TIME = "user_default_sort_time";
    public static final String CLICK_TO_SHOW_MEDIA_IN_GALLERY_LAYOUT = "click_to_show_media_in_gallery_layout";
    public static final String HIDE_POST_TYPE = "hide_post_type";
    public static final String HIDE_SUBREDDIT_AND_USER_PREFIX = "hide_subreddit_and_user_prefix";
    public static final String HIDE_THE_NUMBER_OF_VOTES = "hide_the_number_of_votes";
    public static final String HIDE_THE_NUMBER_OF_COMMENTS = "hide_the_number_of_comments";
    public static final String BACKUP_SETTINGS = "backup_settings";
    public static final String RESTORE_SETTINGS = "restore_settings";
    public static final String SHOW_SUICIDE_PREVENTION_ACTIVITY = "show_suicide_prevention_activity";
    public static final String LOVE_ANIMATION = "love_animation";
    public static final String SWIPE_BETWEEN_POSTS = "swipe_between_posts";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_CARD_LAYOUT_2 = "number_of_columns_in_post_feed_portrait_card_layout_2";
    public static final String NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_CARD_LAYOUT_2 = "number_of_columns_in_post_feed_landscape_card_layout_2";
    public static final String DISABLE_NSFW_FOREVER = "disable_nsfw_forever";
    public static final String SHOW_ONLY_ONE_COMMENT_LEVEL_INDICATOR = "show_only_one_comment_level_indicator";
    public static final String ENABLE_MATERIAL_YOU = "enable_material_you";
    /** The system color the Material You themes were last built from, to rebuild them when it changes. */
    public static final String MATERIAL_YOU_SENTRY_COLOR = "material_you_sentry_color";
    public static final String APPLY_MATERIAL_YOU = "apply_material_you";
    public static final String VIDEO_PLAYER_AUTOMATIC_LANDSCAPE_ORIENTATION = "video_player_automatic_landscape_orientation";
    public static final String REMEMBER_MUTING_OPTION_IN_POST_FEED = "remember_muting_option_in_post_feed";
    public static final String DEFAULT_LINK_POST_LAYOUT_KEY = "default_link_post_layout";
    public static final String USE_BOTTOM_TOOLBAR_IN_MEDIA_VIEWER = "use_bottom_toolbar_in_media_viewer";
    public static final String LOCK_SCREEN_ANIMATION = "lock_screen_animation";

    public static final String ORIGINAL_APP = "original_app";
    public static final String ETERNITY_APP = "eternity_app";
    public static final String ENABLE_FOLD_SUPPORT = "enable_fold_support";
    public static final String LOOP_VIDEO = "loop_video";
    public static final String DEFAULT_PLAYBACK_SPEED = "default_playback_speed";
    public static final String LEGACY_AUTOPLAY_VIDEO_CONTROLLER_UI = "legacy_autoplay_video_controller_ui";
    public static final String PINCH_TO_ZOOM_VIDEO = "pinch_to_zoom_video";
    public static final String FIXED_HEIGHT_PREVIEW_IN_CARD = "fixed_height_preview_in_card";
    public static final String HIDE_TEXT_POST_CONTENT = "hide_text_post_content";
    public static final String HIDE_COMMENT_AWARDS = "hide_comment_awards";
    public static final String SHOW_FEWER_TOOLBAR_OPTIONS_THRESHOLD = "show_fewer_toolbar_options_threshold";
    public static final String SHOW_AUTHOR_AVATAR = "show_author_avatar";
    public static final String ALWAYS_SHOW_CHILD_COMMENT_COUNT = "always_show_child_comment_count";
    public static final String HIDE_UPVOTE_RATIO = "hide_upvote_ratio";
    public static final String POST_FEED_MAX_RESOLUTION = "post_feed_max_resolution";
    public static final String EASIER_TO_WATCH_IN_FULL_SCREEN = "easier_to_watch_in_full_screen";
    public static final String HIDE_THE_NUMBER_OF_VOTES_IN_COMMENTS = "hide_the_number_of_votes_in_comments";
    public static final String COMMENT_DIVIDER_TYPE = "comment_divider_type";
    public static final String COMMENT_FILTER = "comment_filter";

    public static final String DEFAULT_PREFERENCES_FILE = "eu.toldi.infinityforlemmy_preferences";
    public static final String MAIN_PAGE_TABS_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.main_page_tabs";

    public static final String BOTTOM_APP_BAR_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.bottom_app_bar";

    public static final String NSFW_AND_SPOILER_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.nsfw_and_spoiler";
    public static final String NSFW_BASE = "_nsfw";
    /** Whether an account wants to see NSFW posts and communities; null and "-" both stand for no account. */
    public static boolean isNsfwAllowed(SharedPreferences settings, SharedPreferences nsfwSettings, @Nullable String accountName) {
        return !settings.getBoolean(DISABLE_NSFW_FOREVER, false)
                && nsfwSettings.getBoolean((accountName == null || accountName.equals("-") ? "" : accountName) + NSFW_BASE, false);
    }
    public static final String BLUR_NSFW_BASE = "_blur_nsfw";
    public static final String DO_NOT_BLUR_NSFW_IN_NSFW_SUBREDDITS = "do_not_blur_nsfw_in_nsfw_subreddits";

    public static final String POST_HISTORY_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.post_history";
    public static final String MARK_POSTS_AS_READ_BASE = "_mark_posts_as_read";
    public static final String MARK_POSTS_AS_READ_ON_SCROLL_BASE = "_mark_posts_as_read_on_scroll";
    public static final String HIDE_READ_POSTS_AUTOMATICALLY_BASE = "_hide_read_posts_automatically";
    public static final String HIDE_READ_POSTS_AUTOMATICALLY_IN_COMMUNITIES_BASE = "_hide_read_posts_automatically_in_subreddits";
    public static final String HIDE_READ_POSTS_AUTOMATICALLY_IN_USERS_BASE = "_hide_read_posts_automatically_in_users";
    public static final String HIDE_READ_POSTS_AUTOMATICALLY_IN_SEARCH_BASE = "_hide_read_posts_automatically_in_search";
    public static final String DONT_HIDE_SAVED_READ_POSTS = "dont_hide_saved_posts";
    public static final String DONT_HIDE_OWN_READ_POSTS = "dont_hide_own_posts";

    public static final String CURRENT_ACCOUNT_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.current_account";
    public static final String ACCOUNT_NAME = "account_name";
    public static final String ACCESS_TOKEN = "access_token";

    public static final String BEARER_TOKEN_AUTH = "bearer_token_auth";
    public static String instanceBearerAuthKey(String instance) {
        return BEARER_TOKEN_AUTH + ":" + (instance.endsWith("/") ? instance.substring(0, instance.length() - 1) : instance);
    }

    public static boolean isCurrentAccount(SharedPreferences preferences, String account, String instance, String token) {
        return Objects.equals(account, preferences.getString(ACCOUNT_QUALIFIED_NAME, null))
                && Objects.equals(instance, preferences.getString(ACCOUNT_INSTANCE, null))
                && Objects.equals(token, preferences.getString(ACCESS_TOKEN, null));
    }
    public static final String ACCOUNT_IMAGE_URL = "account_image_url";
    public static final String INBOX_COUNT = "inbox_count";
    /** Whether the current account administers its instance. */
    public static final String ACCOUNT_IS_ADMIN = "account_is_admin";
    /** The full names of the communities that the current account moderates. */
    private static final String MODERATED_COMMUNITIES = "moderated_communities";

    /** Stores what the current account may do beyond others; null stands for nothing. */
    public static SharedPreferences.Editor putRoles(SharedPreferences.Editor editor, @Nullable MyUserInfo user) {
        return editor.putBoolean(ACCOUNT_IS_ADMIN, user != null && user.isAdmin())
                .putStringSet(MODERATED_COMMUNITIES, user == null ? Collections.emptySet() : user.getModeratedCommunities());
    }

    /** Whether the current account can moderate the community with this full name, which administrators always can. */
    public static boolean isModerator(SharedPreferences currentAccount, String community) {
        return currentAccount.getBoolean(ACCOUNT_IS_ADMIN, false)
                || currentAccount.getStringSet(MODERATED_COMMUNITIES, Collections.emptySet()).contains(community);
    }
    public static final String INBOX_COUNT_ACCOUNT = "inbox_count_account";

    /** The last unread inbox count fetched for the current account, so every screen's Inbox button can show it. */
    public static int inboxCount(SharedPreferences currentAccount) {
        String account = currentAccount.getString(ACCOUNT_QUALIFIED_NAME, null);
        return account != null && account.equals(currentAccount.getString(INBOX_COUNT_ACCOUNT, null))
                ? currentAccount.getInt(INBOX_COUNT, 0) : 0;
    }

    public static void storeInboxCount(SharedPreferences currentAccount, int count) {
        currentAccount.edit().putString(INBOX_COUNT_ACCOUNT, currentAccount.getString(ACCOUNT_QUALIFIED_NAME, null))
                .putInt(INBOX_COUNT, Math.max(0, count)).apply();
    }

    /** Applies a ChangeInboxCountEvent value to the stored count: a negative value is a change, otherwise a new count. */
    public static int changeInboxCount(SharedPreferences currentAccount, int change) {
        int count = change < 0 ? Math.max(0, inboxCount(currentAccount) + change) : change;
        storeInboxCount(currentAccount, count);
        return count;
    }
    public static final String REDGIFS_ACCESS_TOKEN = "redgifs_access_token";

    public static final String NAVIGATION_DRAWER_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.navigation_drawer";
    public static final String COLLAPSE_ACCOUNT_SECTION = "collapse_account_section";
    public static final String COLLAPSE_REDDIT_SECTION = "collapse_reddit_section";
    public static final String COLLAPSE_PREFERENCES_SECTION = "collapse_preferences_section";
    public static final String COLLAPSE_FAVORITE_SUBREDDITS_SECTION = "collapse_favorite_subreddits_section";
    public static final String COLLAPSE_SUBSCRIBED_SUBREDDITS_SECTION = "collapse_subscribed_subreddits_section";
    public static final String HIDE_FAVORITE_SUBREDDITS_SECTION = "hide_favorite_subreddits_sections";
    public static final String HIDE_SUBSCRIBED_SUBREDDITS_SECTIONS = "hide_subscribed_subreddits_sections";

    public static final String POST_DETAILS_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.post_details";
    public static final String SEPARATE_POST_AND_COMMENTS_IN_PORTRAIT_MODE = "separate_post_and_comments_in_portrait_mode";
    public static final String SEPARATE_POST_AND_COMMENTS_IN_LANDSCAPE_MODE = "separate_post_and_comments_in_landscape_mode";

    public static final String SECURITY_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.security";
    public static final String REQUIRE_AUTHENTICATION_TO_GO_TO_ACCOUNT_SECTION_IN_NAVIGATION_DRAWER = "require_auth_to_account_section";
    public static final String SECURE_MODE = "secure_mode";
    public static final String APP_LOCK = "app_lock";
    public static final String APP_LOCK_TIMEOUT = "app_lock_timeout";
    public static final String LAST_FOREGROUND_TIME = "last_foreground_time";

    public static final String INTERNAL_SHARED_PREFERENCES_FILE = "eu.toldi.infinityforlemmy.internal";
    public static final String HAS_REQUESTED_NOTIFICATION_PERMISSION = "has_requested_notification_permission";

    //Legacy Settings

    public static final String ACCOUNT_INSTANCE = "account_instance";
    public static final String ACCOUNT_QUALIFIED_NAME = "account_qualified_name";
    public static final String CAN_DOWNVOTE = "can_downvote";
    public static final String SHOW_STATISTICS = "show_statistics";

    public static final String SHARE_LINK_ON_LOCAL_INSTANCE = "share_link_on_local_instance";

    public static final String ICON_PREFERENCE = "icon_preference";
}
