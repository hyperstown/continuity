#!/usr/bin/env python3
"""Check signing in and signing up: what the forms say about their fields, the rules of an instance for new accounts, and a
forgotten password."""

import base64
import time

from android_ui import add_only, check_parser, run_steps, serve_fixture, tested_app
from forum_fixture import ForumFixture, ForumHandler
from inbox_fixture import person, png_image

GUEST_PORT = 19163
STRICT = {"registration_mode": "RequireApplication", "application_question": "Why do you like **tea**?", "legal_information": "Be kind.",
          "require_email_verification": True, "captcha_enabled": True}


class SignUpHandler(ForumHandler):
    """An instance that takes new accounts in the way that the rules of the fixture say."""
    for_guests = "user/login", "user/register", "user/password_reset"

    def get_site(self, query, account):
        status, site = super().get_site(query, account)
        site["site_view"]["local_site"].update(self.server.rules)
        return status, site

    def get_user_get_captcha(self, query, account):
        self.server.captchas += 1
        return 200, {"ok": {"uuid": f"captcha-{self.server.captchas}", "png": base64.b64encode(png_image(240, 80)).decode(), "wav": ""}}

    def post_user_login(self, data, account):
        """The one account that there is needs a code, too."""
        if (data["username_or_email"], data["password"]) != ("tester", "fixture"):
            return 401, {"error": "incorrect_login"}
        code = data.get("totp_2fa_token")
        if code != "123456":
            return 400, {"error": "missing_totp_token" if code is None else "incorrect_totp_token"}
        return 200, {"jwt": "fixture-one"}

    def post_user_register(self, data, account):
        fx = self.server
        if fx.rules.get("captcha_enabled") and (data.get("captcha_uuid"), data.get("captcha_answer")) != (f"captcha-{fx.captchas}", "tea"):
            return 400, {"error": "captcha_incorrect"}
        waits, verifies = "RequireApplication" == fx.rules.get("registration_mode"), fx.rules.get("require_email_verification", False)
        if not waits and not verifies:
            fx.accounts["fixture-new"] = fx.newcomer
        return 200, {"jwt": None if waits or verifies else "fixture-new", "registration_created": waits, "verify_email_sent": verifies}

    def post_user_password_reset(self, data, account):
        return 200, {"success": True}


class SignUpFixture(ForumFixture):
    def __init__(self, guest_port):
        super().__init__(guest_port, SignUpHandler)
        self.rules, self.captchas = {}, 0
        self.newcomer = person(self.origin, "newbie", 41)
        self.people.append(self.newcomer)
        self.followed[41], self.choices[41] = [], {}


def focused(phone):
    """The id of the field that has the focus."""
    time.sleep(1)
    return next((node.get("resource-id", "").split("/")[-1] for node in phone.nodes() if node.get("focused") == "true"), None)


def open_form(phone, fixture, **rules):
    fixture.rules = rules
    fixture.asked.clear()
    phone.restart("LoginActivity", "--es", "INPUT_INSTANCE", fixture.origin)
    phone.scroll_to("Create an account")
    phone.element("register_on_instance", tap=True)


def check_missing_fields(phone, fixture):
    """The page says below each field what is wrong with it, until the user changes that."""
    phone.start("LoginActivity", "--es", "INPUT_INSTANCE", "me@lemmy.world")
    phone.element("user_login_button", tap=True)
    wrong = {"instance_url_input": "Enter the address of an instance", "username_input": "The username field cannot be left empty.",
             "user_password_input": "The password field cannot be left empty."}
    for text in wrong.values():
        phone.await_text(text)
    assert (field := focused(phone)) == "instance_url_input", f"The first wrong field does not have the focus, but {field}"
    phone.enter("username_input", "tester")
    phone.await_text(wrong["username_input"], gone=True)
    phone.await_text(wrong["user_password_input"])
    assert not fixture.asked_for("user/login"), "The app signs in without a password"
    print("Every wrong field is named, and no longer once it changes.", flush=True)


def check_codes(phone, fixture):
    """An account can need a code as well. A missing one is not a wrong one."""
    phone.restart("LoginActivity", "--es", "INPUT_INSTANCE", fixture.origin, "--es", "INPUT_USERNAME", "tester")
    phone.enter("user_password_input", "fixture")
    for text, digits in ("This account uses two-factor authentication.", "123"), ("This code is wrong", "456"):
        phone.element("user_login_button", tap=True)
        phone.await_text(text)
        assert (field := focused(phone)) == "user_2fa_token_input", f"The code does not have the focus, but {field}"
        phone.enter("user_2fa_token_input", digits)
        phone.await_text(text, gone=True)
    phone.element("user_login_button", tap=True)
    phone.await_activity("LoginActivity", active=False)
    print("A missing code and a wrong one have their own texts.", flush=True)


def check_application(phone, fixture):
    """An instance that wants everything: an application, an address that it can write to, and the answer to a challenge."""
    open_form(phone, fixture, **STRICT)
    phone.await_text("Be kind.\n\nWhy do you like tea?")
    for label in "Username", "Email", "Application answer", "Challenge answer":
        phone.element(label)
    # The form goes to the first field that is not right yet. A password of five signs is too short, so it gets some more.
    for field, text in (("signup_username", "newbie"), ("signup_email", "me@mail.test"), ("signup_password", "short"), ("signup_password", "andmore"),
                        ("signup_confirm", "shortandmore"), ("signup_answer", "It%sis%swarm"), ("signup_captcha", "coffee")):
        phone.element("signup_submit", tap=True)
        assert (found := focused(phone)) == field, f"The form goes to {found} instead of {field}"
        assert not fixture.asked_for("user/register"), f"The form is sent without a proper {field}"
        phone.enter(field, text)
    phone.element("signup_submit", tap=True)
    phone.await_text("captcha incorrect")
    phone.enter("signup_captcha", "tea")
    phone.element("signup_submit", tap=True)
    fixture.await_request("Signing up", "user/register", username="newbie", email="me@mail.test", password="shortandmore",
                          password_verify="shortandmore", answer="It is warm", captcha_uuid="captcha-2", captcha_answer="tea")
    phone.await_text("Check your email to verify your account.\nThe instance will review your application.")
    phone.element("OK", tap=True)
    # The page is ready for signing in then. Old versions of Android name the field after its text.
    phone.await_text("newbie")
    print("The form follows the rules of the instance and says what comes next.", flush=True)


def check_open_instance(phone, fixture):
    """Where nobody has to agree, the new account is signed in at once. Without need, nobody has to tell an address."""
    open_form(phone, fixture)
    phone.element("Email (optional)")
    found = phone.texts()
    assert "Application answer" not in found and "Challenge answer" not in found, f"The form asks too much: {found}"
    for field, text in ("signup_username", "newbie"), ("signup_password", "long-enough"), ("signup_confirm", "long-enough"):
        phone.enter(field, text)
    phone.element("signup_submit", tap=True)
    phone.await_activity("LoginActivity", active=False)
    sent = [request["parameters"] for request in fixture.asked_for("user/register")]
    assert len(sent) == 1 and not {"email", "answer", "captcha_answer"} & set(sent[0]), f"The app sends {sent}"
    fixture.asked.clear()
    phone.restart("MainActivity")
    feed, *_ = fixture.await_request("The feed", "post/list")
    assert feed["account"] == "newbie", f"The new account is not signed in, but {feed['account']}"
    print("A new account is signed in at once where nobody has to agree.", flush=True)


def check_closed_instance(phone, fixture):
    open_form(phone, fixture, registration_mode="Closed")
    phone.await_text("Registration is closed on this instance.")
    submit = phone.element("signup_submit")
    assert submit.get("enabled") == "false", "A form that nobody reads can be sent"
    print("An instance that takes no accounts says so.", flush=True)


def check_forgotten_password(phone, fixture):
    phone.restart("LoginActivity", "--es", "INPUT_INSTANCE", fixture.origin, "--es", "INPUT_USERNAME", "me@mail.test")
    phone.scroll_to("Forgot password?")
    phone.element("forgot_password", tap=True)
    phone.await_text("Enter the email address of your account on 127.0.0.1.")
    phone.element("Send", tap=True)
    fixture.await_request("A forgotten password", "user/password_reset", email="me@mail.test")
    print("The instance sends a new password to the address of the account.", flush=True)


def main():
    args = add_only(check_parser(__doc__)).parse_args()
    with tested_app(args) as phone:
        with serve_fixture(phone, SignUpFixture(GUEST_PORT), GUEST_PORT) as fixture:
            run_steps(args, (phone, fixture), check_missing_fields, check_codes, check_application, check_open_instance, check_closed_instance,
                      check_forgotten_password)


if __name__ == "__main__":
    main()
