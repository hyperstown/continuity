#!/usr/bin/env python3
"""Check how communities and people are named: the page with the choices and its examples, posts and comments with each of them, the mark
of bots, and the switches of older versions, which count until something is chosen."""

import time

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture

GUEST_PORT = 19165
CHOICES = ("community_name_style", "community_name_instances", "user_name_style", "user_name_instances")
EXAMPLES = ("name_other_community", "name_own_person", "name_own_community", "name_other_person")
POST = 21


def names(phone, *ids):
    """The names on the screen, from the top to the bottom."""
    return [node.get("text") for node in phone.nodes() if node.get("resource-id", "").removeprefix(phone.app + ":id/") in ids]


def await_names(phone, wanted, *ids):
    """Waits until the first names are these."""
    deadline = time.monotonic() + 30
    while (found := names(phone, *ids))[:len(wanted)] != wanted:
        assert time.monotonic() < deadline, f"The names should be {wanted}, not {found}"
        time.sleep(0.5)


def await_examples(phone, *wanted):
    """Waits until the examples are named like this. They are at the top of the page."""
    for _ in range(4):
        if len(names(phone, *EXAMPLES)) == len(EXAMPLES):
            break
        phone.swipe((0.5, 0.4), (0.5, 0.85), 300)
    await_names(phone, list(wanted), *EXAMPLES)


def choose(phone, label, choice):
    phone.scroll_to(label)
    phone.element(label, tap=True)
    phone.element(choice, tap=True)
    time.sleep(1)


def check_page(phone, fixture):
    """Each choice shows in the examples at once."""
    phone.set_preferences(**dict.fromkeys(CHOICES), mark_new_accounts=False)
    phone.open_setting("Interface", "Names")
    home = fixture.host
    await_examples(phone, "Open Source@lemmy.example", f"Jane Doe@{home}", f"Pictures of Cats@{home}", "Daily Cat@lemmy.example")
    choose(phone, "Name of a community", "c/name")
    await_examples(phone, "c/opensource@lemmy.example", f"Jane Doe@{home}", f"c/cats@{home}", "Daily Cat@lemmy.example")
    choose(phone, "Instance of a community", "Only if it is not yours")
    await_examples(phone, "c/opensource@lemmy.example", f"Jane Doe@{home}", "c/cats", "Daily Cat@lemmy.example")
    choose(phone, "Name of a user", "Username")
    choose(phone, "Instance of a user", "Never")
    await_examples(phone, "c/opensource@lemmy.example", "jane", "c/cats", "daily_cat")
    print("The page shows what each choice means.", flush=True)

    # Without choosing anything else
    phone.restart("MainActivity")
    await_names(phone, ["c/sample", "teafan"], "post_community", "post_author")
    print("Posts are named like the examples.", flush=True)


def check_posts(phone, fixture):
    home = fixture.host
    for style, instances, community, person in (
            (None, None, f"Sample talk@{home}", "Tea Fan@other.test"),
            ("display_name", "others", "Sample talk", "Tea Fan@other.test"),
            ("name", "none", "sample", "teafan"),
            ("prefixed_name", "all", f"c/sample@{home}", "u/teafan@other.test")):
        phone.set_preferences(community_name_style=style, community_name_instances=instances, user_name_style=style, user_name_instances=instances)
        phone.restart("MainActivity")
        await_names(phone, [community, person], "post_community", "post_author")
        phone.restart("ViewPostDetailActivity", "--ei", "EPI", str(POST))
        await_names(phone, [community, person], "post_community", "post_author")
        # The first comment is by the user, the others by the author of the post.
        own = {None: "Shown Name", "display_name": "Shown Name", "name": "tester", "prefixed_name": "u/tester"}[style]
        await_names(phone, [own + ("" if instances in ("others", "none") else f"@{home}"), person], "comment_author")
        print(f"{style or 'As it was'}, {instances or 'all'}: {community}, {person}", flush=True)
    phone.set_preferences(**dict.fromkeys(CHOICES))


def check_bot(phone, fixture):
    """The mark of a bot is a picture, which screen readers read as a word."""
    for is_bot in True, False:
        fixture.fan["bot_account"] = is_bot
        phone.restart("ViewPostDetailActivity", "--ei", "EPI", str(POST))
        deadline = time.monotonic() + 30
        while True:
            found = [node.get("content-desc") for node in phone.nodes()
                     if node.get("resource-id", "").endswith(("/post_author", "/comment_author")) and node.get("text", "").startswith("Tea Fan")]
            if len(found) > 1 and all(text.endswith(", Bot") == is_bot for text in found):
                break
            assert time.monotonic() < deadline, f"The post and its comments are {'' if is_bot else 'not '}by a bot: {found}"
            time.sleep(0.5)
    print("Bots have a mark, in posts and in comments.", flush=True)


def check_old_switches(phone, fixture):
    """Who had hidden the instances or the display names in an older version does not have to do it again."""
    phone.set_preferences(**dict.fromkeys(CHOICES), hide_subreddit_and_user_prefix=True, post_display_name_instead_of_user_name=False)
    phone.restart("MainActivity")
    await_names(phone, ["sample", "teafan"], "post_community", "post_author")
    phone.open_setting("Interface", "Names")
    await_examples(phone, "opensource", "jane", "cats", "daily_cat")
    choose(phone, "Name of a community", "Display name")
    await_examples(phone, "Open Source", "jane", "Pictures of Cats", "daily_cat")
    phone.restart("MainActivity")
    await_names(phone, ["Sample talk", "teafan"], "post_community", "post_author")
    phone.set_preferences(**dict.fromkeys(CHOICES), hide_subreddit_and_user_prefix=None, post_display_name_instead_of_user_name=None)
    print("The switches of older versions count until something else is chosen.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        fixture = ForumFixture(GUEST_PORT)
        with serve_fixture(phone, fixture, GUEST_PORT):
            phone.clear_data()
            phone.sign_in("tester", fixture.origin)
            run_steps(args, (phone, fixture), check_page, check_posts, check_bot, check_old_switches)


if __name__ == "__main__":
    main()
