/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.launcher3.settings.compose

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

/** The icon of a setting or of a part of the settings. */
internal fun settingsIcon(key: String?): ImageVector =
    when (key) {
        // The parts of the pages
        "home_screen",
        "pref_home_icons_category",
        "home_screen_category" -> Icons.Rounded.Home
        "app_drawer",
        "pref_drawer_icons_category" -> Icons.Rounded.Apps
        "pref_icon_shape_size_category" -> Icons.Rounded.Category
        "pref_icon_notifications_category" -> Icons.Rounded.Notifications
        "icons",
        "pref_themed_icons_category" -> Icons.Rounded.Palette
        "home_dock_category" -> Icons.Rounded.CallToAction
        "home_search_category",
        "drawer_search_category" -> Icons.Rounded.Search
        "home_more_category" -> Icons.Rounded.Tune
        "drawer_look_category" -> Icons.Rounded.GridView
        "drawer_background_category" -> Icons.Rounded.Opacity
        "drawer_pinned_category" -> Icons.Rounded.PushPin
        "drawer_labels_category" -> Icons.Rounded.TextFields
        "search_sources_category" -> Icons.Rounded.FindInPage
        "search_behavior_category" -> Icons.Rounded.Tune
        "recents",
        "recents_category_general" -> Icons.Rounded.ViewCarousel
        "recents_gestures_category",
        "gestures_category" -> Icons.Rounded.Swipe
        "recents_category_actions" -> Icons.Rounded.SmartButton
        "misc_animation_category" -> Icons.Rounded.Animation
        "misc_system_category" -> Icons.Rounded.PhoneAndroid

        // Icons
        "pref_icon_pack",
        "pref_drawer_icon_pack" -> Icons.Rounded.Apps
        "pref_home_themed_icons",
        "pref_drawer_themed_icons",
        "themed_icons" -> Icons.Rounded.Contrast
        "pref_icon_shape" -> Icons.Rounded.Category
        "pref_folder_shape",
        "pref_drawer_list" -> Icons.Rounded.Folder
        "pref_icon_badging" -> Icons.Rounded.Notifications
        "pref_notification_badge_count" -> Icons.Rounded.LooksOne
        "pref_notification_dot_avatar" -> Icons.Rounded.AccountCircle
        "pref_notification_dot_block_list_enabled" -> Icons.Rounded.Block
        "pref_notification_dot_block_list" -> Icons.Rounded.NotificationsOff
        "themed_icon_color_preset" -> Icons.Rounded.Palette
        "themed_icon_background_color" -> Icons.Rounded.FormatColorFill
        "themed_icon_foreground_color" -> Icons.Rounded.FormatColorText

        // Home screen
        "pref_desktop_show_labels",
        "pref_drawer_show_labels" -> Icons.Rounded.TextFields
        "pref_workspace_lock",
        "pref_swipe_down_to_lock" -> Icons.Rounded.Lock
        "pref_show_statusbar" -> Icons.Rounded.SignalCellularAlt
        "pref_dark_status_bar",
        "pref_app_drawer_custom_color_dark" -> Icons.Rounded.DarkMode
        "pref_auto_hide_dots" -> Icons.Rounded.MoreHoriz
        "pref_show_top_shadow" -> Icons.Rounded.Gradient
        "pref_add_icon_to_home" -> Icons.Rounded.AddToHomeScreen
        "pref_folder_preview_blur",
        "pref_hotseat_blur",
        "pref_search_bar_blur",
        "pref_widget_blur",
        "pref_app_launch_blur",
        "pref_app_drawer_glass",
        "pref_recents_actions_blur" -> Icons.Rounded.BlurOn
        "pref_single_page_center" -> Icons.Rounded.CenterFocusWeak
        "pref_freeform_layout" -> Icons.Rounded.Dashboard
        "pref_enable_minus_one" -> Icons.Rounded.Newspaper
        "settings_glance",
        "at_a_glance_category" -> Icons.Rounded.Schedule
        "pref_quickspace" -> Icons.Rounded.Visibility
        "pref_smartspace",
        "pref_search_glanceable" -> Icons.Rounded.AutoAwesome
        "pref_at_a_glance_black",
        "pref_all_apps_dark_text" -> Icons.Rounded.FormatColorText
        "smartspace_events",
        "pref_search_events" -> Icons.Rounded.Event
        "pref_quickspace_style",
        "pref_workspace_unlock_animation_style" -> Icons.Rounded.Style
        "pref_quickspace_clock_system_font" -> Icons.Rounded.FontDownload
        "pref_quickspace_clock_custom_color",
        "pref_quickspace_clock_color",
        "pref_dock_theme",
        "pref_app_drawer_custom_color_enabled" -> Icons.Rounded.ColorLens
        "pref_quickspace_psonality" -> Icons.Rounded.Mood
        "pref_quickspace_np",
        "pref_dock_music_search" -> Icons.Rounded.MusicNote
        "pref_quickspace_weather" -> Icons.Rounded.WbSunny
        "pref_quickspace_weather_provider" -> Icons.Rounded.Cloud
        "pref_quickspace_weather_city" -> Icons.Rounded.LocationCity
        "pref_quickspace_weather_text" -> Icons.Rounded.Thermostat
        "pref_dock_custom_icon_count" -> Icons.Rounded.Numbers
        "pref_show_hotseat_bg" -> Icons.Rounded.CallToAction
        "pref_hotseat_shape" -> Icons.Rounded.RoundedCorner
        "pref_hotseat_bottom_space_default" -> Icons.Rounded.VerticalAlignBottom
        "pref_dock_search",
        "pref_app_drawer_pill_search_bar" -> Icons.Rounded.Search
        "pref_qsb_style_google",
        "pref_search_engine" -> Icons.Rounded.TravelExplore
        "pref_compact_search_bar",
        "pref_recents_meminfo_zram" -> Icons.Rounded.Compress
        "pref_compact_search_bar_action",
        "pref_search_actions",
        "pref_sleep_gesture" -> Icons.Rounded.TouchApp
        "pref_spotlight_suggestions" -> Icons.Rounded.TipsAndUpdates
        "pref_dock_universal_search",
        "pref_universal_search" -> Icons.Rounded.FindInPage
        "pref_hotseat_qsb_height" -> Icons.Rounded.Height
        "pref_dock_search_widget",
        "settings_widgets",
        "widgets_category" -> Icons.Rounded.Widgets
        "settings_wallpaper",
        "home_wallpaper_category" -> Icons.Rounded.Wallpaper
        "pref_allow_wallpaper_scrolling" -> Icons.Rounded.Swipe
        "pref_allow_wallpaper_zooming" -> Icons.Rounded.ZoomIn
        "pref_alternative_wallpaper_zooming" -> Icons.Rounded.ZoomOut
        "pref_short_parallax" -> Icons.Rounded.Layers
        "pref_wallpaper_carousel" -> Icons.Rounded.Collections
        "pref_wallpaper_carousel_lockscreen" -> Icons.Rounded.ScreenLockPortrait
        "pref_widget_clear_background" -> Icons.Rounded.LayersClear
        "pref_free_widget_resize" -> Icons.Rounded.AspectRatio
        "pref_clear_home_screen",
        "pref_search_clear_history" -> Icons.Rounded.DeleteSweep

        // App drawer
        "pref_app_drawer_style" -> Icons.Rounded.GridView
        "pref_app_drawer_sorting_mode" -> Icons.Rounded.SortByAlpha
        "pref_app_drawer_custom_color_light" -> Icons.Rounded.LightMode
        "pref_drawer_open_keyboard" -> Icons.Rounded.Keyboard
        "pref_allapps_search_placement" -> Icons.Rounded.VerticalAlignTop
        "pref_pinned_apps_enabled" -> Icons.Rounded.PushPin
        "pref_pinned_apps_list" -> Icons.Rounded.Apps
        "pref_drawer_scrollbar" -> Icons.Rounded.UnfoldMore
        "pref_enable_two_line_toggle" -> Icons.Rounded.WrapText
        "pref_search_shortcuts" -> Icons.Rounded.AppShortcut
        "pref_search_conversations" -> Icons.Rounded.Forum
        "pref_search_contacts" -> Icons.Rounded.Person
        "pref_search_qs_tiles" -> Icons.Rounded.ToggleOn
        "pref_search_settings" -> Icons.Rounded.Settings
        "pref_search_calculator" -> Icons.Rounded.Calculate
        "pref_search_files" -> Icons.Rounded.InsertDriveFile
        "pref_search_photos" -> Icons.Rounded.Photo
        "pref_search_quick_actions" -> Icons.Rounded.Bolt
        "pref_search_app_content" -> Icons.Rounded.Article
        "pref_search_web_suggestions" -> Icons.Rounded.Language
        "pref_search_history" -> Icons.Rounded.History
        "pref_search_recent_screenshots",
        "pref_recents_screenshot" -> Icons.Rounded.Screenshot
        "pref_search_recent_downloads" -> Icons.Rounded.Download
        "pref_search_section_order",
        "pref_overscroll_settings" -> Icons.Rounded.SwapVert

        // Recents
        "pref_recents_style" -> Icons.Rounded.ViewCarousel
        "pref_recents_overview_style" -> Icons.Rounded.ViewAgenda
        "pref_recents_scroll_vibrate",
        "pref_sleep_gesture_haptic" -> Icons.Rounded.Vibration
        "pref_start_freeform_by_gesture" -> Icons.Rounded.PictureInPicture
        "pref_overview_gesture_action" -> Icons.Rounded.Splitscreen
        "pref_recents_lens" -> Icons.Rounded.CenterFocusStrong
        "pref_recents_clear_all" -> Icons.Rounded.ClearAll
        "pref_recents_meminfo" -> Icons.Rounded.Memory

        // Miscellaneous
        "pref_sleep_gesture_animation" -> Icons.Rounded.Animation
        "pref_sleep_gesture_animation_style" -> Icons.Rounded.AutoAwesomeMotion
        "pref_workspace_page_transition" -> Icons.Rounded.AutoStories
        "pref_app_animation_speed" -> Icons.Rounded.Speed
        "pref_icon_landing_impact" -> Icons.Rounded.FilterTiltShift
        "pref_workspace_unlock_animation" -> Icons.Rounded.LockOpen
        "pref_allowRotation" -> Icons.Rounded.ScreenRotation
        "pref_navbar_burn_in_protection" -> Icons.Rounded.Shield
        "pref_trust_apps" -> Icons.Rounded.VerifiedUser
        "pref_suggestions" -> Icons.Rounded.Lightbulb
        "pref_restart" -> Icons.Rounded.RestartAlt

        // Numbers
        "pref_custom_icon_size" -> Icons.Rounded.PhotoSizeSelectLarge
        "pref_custom_font_size" -> Icons.Rounded.FormatSize
        "themed_icon_scale" -> Icons.Rounded.OpenInFull
        "pref_dock_icon_count" -> Icons.Rounded.Numbers
        "pref_app_drawer_opacity",
        "pref_hotseat_opacity",
        "pref_hotseat_qsb_opacity",
        "pref_recents_opacity" -> Icons.Rounded.Opacity
        "pref_blur_depth" -> Icons.Rounded.BlurOn
        "pref_search_radius_size",
        "pref_recents_task_corner_radius" -> Icons.Rounded.RoundedCorner
        "pref_hotseat_qsb_stroke_width" -> Icons.Rounded.LineWeight
        "pref_row_height" -> Icons.Rounded.Height
        "pref_search_max_per_section" -> Icons.Rounded.FormatListNumbered
        "pref_start_freeform_progress" -> Icons.Rounded.PictureInPicture
        "pref_workspace_unlock_animation_intensity" -> Icons.Rounded.Bolt
        "pref_workspace_unlock_animation_speed",
        "pref_overscroll_velocity_scale" -> Icons.Rounded.Speed
        "pref_navbar_burn_in_interval" -> Icons.Rounded.Timer
        "pref_overscroll_stiffness" -> Icons.Rounded.FitnessCenter
        "pref_overscroll_damping_ratio" -> Icons.Rounded.Waves
        "pref_overscroll_max_stretch" -> Icons.Rounded.Expand
        else -> Icons.Rounded.Tune
    }
