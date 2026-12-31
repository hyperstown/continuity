#!/usr/bin/env python3
"""Check the themes: choosing one that comes with the app, making, changing, renaming, copying, importing and deleting one's own,
the preview, the settings, and those in the colours of the wallpaper. The steps build on one another."""

import re
import time

from android_ui import add_only, check_parser, run_steps, tested_app

RED = 0xFFFF0000 - 2 ** 32
WHITE = -1
APP_THEMES = [["Indigo", "Light Theme"], ["Indigo Dark", "Dark Theme"], ["Indigo Amoled", "Amoled Theme"]]


def back(phone):
    phone.adb("shell", "input", "keyevent", "4")


def stored(phone, look):
    """The colours of the theme that the user has chosen for the light, dark or amoled look, as the app has stored them."""
    path = f"/data/data/{phone.app}/shared_prefs/eu.toldi.infinityforlemmy.{look}_theme.xml"
    return {name: int(value) for name, value in
            re.findall(r'<int name="(\w+)" value="(-?\d+)" />', phone.adb("shell", f"cat {path} 2>/dev/null || true"))}


def await_stored(phone, look, color, value):
    """Waits until the app has stored this value, or none if it is None."""
    deadline = time.monotonic() + 10
    while stored(phone, look).get(color) != value:
        if time.monotonic() > deadline:
            raise AssertionError(f"The {look} theme has {color} {stored(phone, look).get(color)} instead of {value}")
        time.sleep(0.5)


def listed(phone):
    """The themes on the screen from top to bottom, with what the app uses them for."""
    found = []
    for node in phone.nodes():
        ident = node.get("resource-id", "").rpartition("/")[2]
        if ident == "name":
            found.append([node.get("text"), ""])
        elif ident == "uses" and found:
            found[-1][1] = node.get("text")
    return found


def await_list(phone, *wanted):
    """Waits until the list starts with these themes."""
    wanted = [list(theme) for theme in wanted]
    deadline = time.monotonic() + 20
    while (found := listed(phone))[:len(wanted)] != wanted:
        if time.monotonic() > deadline:
            raise AssertionError(f"The list has {found} instead of {wanted}")
        time.sleep(0.5)


def open_themes(phone):
    phone.restart("ThemesActivity")
    phone.await_text("Predefined Themes")


def choose(phone, theme, entry):
    """Chooses an entry in the menu of a theme."""
    phone.scroll_to(theme)
    phone.element(theme, tap=True)
    phone.await_text("Set as Light Theme")
    phone.scroll_to(entry)
    phone.element(entry, tap=True)
    phone.await_text("Set as Light Theme", gone=True)


def write(phone, text):
    """Replaces the text in the field that has the focus."""
    phone.adb("shell", "input", "keyevent", "123", *["67"] * 40)
    phone.adb("shell", "input", "text", text)
    if "mInputShown=true" in phone.adb("shell", "dumpsys", "input_method"):
        back(phone)


def confirm(phone, enabled=True):
    """Taps the button that says yes, or checks that this is impossible."""
    button = phone.element("android:id/button1")
    assert (button.get("enabled") == "true") == enabled, f"The button is {'not ' if enabled else ''}enabled: {phone.texts()}"
    if enabled:
        phone.element("android:id/button1", tap=True)


def switch_on(phone, label):
    """Taps a row with a switch and waits until that is on."""
    assert phone.beside(label, "choice").get("checked") == "false", f"{label!r} is on already"
    phone.element(label, tap=True)
    deadline = time.monotonic() + 10
    while phone.beside(label, "choice").get("checked") != "true":
        assert time.monotonic() < deadline, f"{label!r} cannot be switched on"
        time.sleep(0.2)


def check_choosing(phone):
    open_themes(phone)
    await_list(phone, *APP_THEMES, ["White", ""])
    assert not stored(phone, "light"), "The app has stored a theme that nobody has chosen"
    choose(phone, "White", "Set as Light Theme")
    await_list(phone, ["White", "Light Theme"], ["Indigo", ""], *APP_THEMES[1:])
    await_stored(phone, "light", "colorPrimary", WHITE)
    choose(phone, "Carbonfox", "Set as Dark Theme")
    phone.restart("ThemesActivity")
    await_list(phone, ["Carbonfox", "Dark Theme"], ["White", "Light Theme"], ["Indigo", ""], ["Indigo Dark", ""], APP_THEMES[2])
    await_stored(phone, "dark", "filledCardViewBackgroundColor", 0xFF282828 - 2 ** 32)
    choose(phone, "Indigo", "Set as Light Theme")
    await_list(phone, ["Carbonfox", "Dark Theme"], ["White", ""], ["Indigo", "Light Theme"], ["Indigo Dark", ""], APP_THEMES[2])
    await_stored(phone, "light", "colorPrimary", None)
    print("The list says which themes the app uses, and every theme can be chosen for every look.", flush=True)


def check_editing(phone):
    open_themes(phone)
    phone.tap_beside("Indigo Dark", "copy")
    phone.await_text("Create Theme")
    phone.element("Color Primary", tap=True)
    phone.element("Color as RRGGBB or AARRGGBB", tap=True)
    write(phone, "12")
    confirm(phone, enabled=False)
    phone.element("Color as RRGGBB or AARRGGBB", tap=True)
    write(phone, "FF0000")
    confirm(phone)
    phone.await_text("Color Primary Dark")
    for leave in (lambda: back(phone), lambda: phone.element("Navigate up", tap=True)):
        leave()
        phone.await_text("Discard unsaved changes?")
        phone.element("android:id/button2", tap=True)
        phone.await_text("Color Primary Dark")
    phone.element("Indigo Dark", tap=True)
    phone.element("Edit Theme Name")
    write(phone, "Night")
    confirm(phone)
    phone.await_text("Night")
    with phone.landscape():
        phone.await_text("Night")
    phone.element("Save", tap=True)
    phone.await_activity("ThemesActivity")
    await_list(phone, ["Carbonfox", ""], ["Night", "Dark Theme"], ["White", ""], ["Indigo", "Light Theme"], ["Indigo Dark", ""])
    await_stored(phone, "dark", "colorPrimary", RED)
    phone.tap_beside("White", "copy")
    switch_on(phone, "Set as Amoled Theme")
    back(phone)
    phone.await_text("Discard unsaved changes?")
    phone.element("Discard", tap=True)
    phone.await_activity("ThemesActivity")
    await_list(phone, ["Carbonfox", ""], ["Night", "Dark Theme"], ["White", ""])
    print("A theme can be made from another one, and nothing is lost without asking.", flush=True)


def check_names(phone):
    open_themes(phone)
    choose(phone, "Night", "Change Name")
    phone.element("Edit Theme Name")
    write(phone, "%s")
    confirm(phone, enabled=False)
    write(phone, "white")
    confirm(phone)
    phone.await_text("A different theme has this name already")
    confirm(phone, enabled=False)
    write(phone, "Evening")
    confirm(phone)
    await_list(phone, ["Carbonfox", ""], ["Evening", "Dark Theme"], ["White", ""], ["Indigo", "Light Theme"])
    await_stored(phone, "dark", "colorPrimary", RED)
    choose(phone, "Evening", "Change Name")
    phone.element("Edit Theme Name")
    write(phone, "White")
    confirm(phone)
    phone.await_text("A different theme has this name already")
    phone.element("Override", tap=True)
    await_list(phone, ["Carbonfox", ""], ["White", "Dark Theme"], ["Indigo", "Light Theme"], ["Indigo Dark", ""])
    await_stored(phone, "dark", "colorPrimary", RED)
    print("Two themes cannot get the same name by accident, and none can be without one.", flush=True)


def check_sharing(phone):
    open_themes(phone)
    choose(phone, "White", "Copy Theme")
    take_over(phone)
    await_list(phone, ["Carbonfox", ""], ["White", "Dark Theme"], ["Indigo", "Light Theme"])
    choose(phone, "White", "Delete Theme")
    phone.await_text("Are you sure you want to delete White?")
    confirm(phone)
    await_list(phone, ["Carbonfox", ""], *APP_THEMES)
    await_stored(phone, "dark", "colorPrimary", None)
    take_over(phone)
    await_list(phone, ["Carbonfox", ""], ["White", "Dark Theme"], ["Indigo", "Light Theme"])
    await_stored(phone, "dark", "colorPrimary", RED)

    print("A theme can be copied and taken over from the clipboard.", flush=True)

    if phone.has_key_combinations:
        choose(phone, "White", "Change Name")
        phone.element("Edit Theme Name")
        # Ctrl+A, Ctrl+C
        phone.adb("shell", "input", "keycombination", "113", "29")
        phone.adb("shell", "input", "keycombination", "113", "31")
        phone.element("android:id/button2", tap=True)
        with phone.patient_messages():
            take_over(phone)
            phone.await_text("Parse Theme Failed")
        print("Other texts there do no harm.", flush=True)


def take_over(phone):
    phone.element("Create Theme", tap=True)
    phone.element("Import Theme", tap=True)
    phone.await_text("Import Theme", gone=True)


def shown(phone, ident):
    """Whether the top screen shows a view with this id. The screen reader does not see samples."""
    dump = phone.adb("shell", "dumpsys", "activity", "top")
    return re.search(rf"\{{\w+ V\S* \S+ \S+ #\w+ \S*?id/{ident}\b", dump[dump.rindex("View Hierarchy:"):]) is not None


def await_shown(phone, ident):
    deadline = time.monotonic() + 15
    while not shown(phone, ident):
        assert time.monotonic() < deadline, f"The preview does not show {ident}"
        time.sleep(0.5)


def check_preview(phone):
    open_themes(phone)
    choose(phone, "White", "Preview")
    phone.await_text("Theme Preview")
    phone.await_text("White")
    for tab, ident in (("Posts", "post_title"), ("Comments", "comment_text"), ("Messages", "message_text")):
        phone.element(tab, tap=True)
        await_shown(phone, ident)
    with phone.landscape():
        phone.await_text("Messages")
        await_shown(phone, "message_text")
    back(phone)
    phone.await_activity("ThemesActivity")
    print("The preview has posts, comments and messages.", flush=True)


def check_settings(phone):
    phone.open_setting("Theme")
    phone.await_text("Manage Themes")
    assert "Light Theme" not in phone.texts(), f"The settings offer to change the app's own theme: {phone.texts()}"
    phone.await_text("Dark Theme")
    phone.await_text("White")
    phone.element("White", tap=True)
    phone.await_activity("EditThemeActivity")
    phone.await_text("Tap to change the name of this theme.")
    back(phone)
    phone.await_activity("SettingsActivity")
    if phone.api_level >= 31:
        phone.scroll_to("Enable Material You")
        phone.element("Enable Material You", tap=True)
        # The themes in use come in above it.
        phone.await_text("Material You Amoled")
        phone.scroll_to("Apply Material You")
        open_themes(phone)
        await_list(phone, ["Carbonfox", ""], ["Material You", "Light Theme"], ["Material You Amoled", "Amoled Theme"],
                   ["Material You Dark", "Dark Theme"], ["White", ""])
    else:
        found = phone.read_list(lambda text: True)
        assert not [text for text in found if "Material You" in text], f"Colors of the wallpaper are offered, which only Android 12 has: {found}"
    phone.open_setting("Advanced", "Delete All Themes in Database")
    confirm(phone)
    phone.await_text("Are you sure?", gone=True)
    open_themes(phone)
    await_list(phone, *APP_THEMES)
    for look in ("light", "dark", "amoled"):
        assert not stored(phone, look), f"The {look} theme is still there"
    print("The settings lead to the themes in use, make them from the wallpaper if Android can, and delete them.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        phone.clear_data()
        run_steps(args, (phone,), check_choosing, check_editing, check_names, check_sharing, check_preview, check_settings)


if __name__ == "__main__":
    main()
