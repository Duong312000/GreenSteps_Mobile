#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Automated 100% Referee & Quality Gate for GreenStepsMobile.
Hydrogen MUST NOT declare <!-- GOAL_COMPLETE --> unless this script outputs:
    TOTAL_SCORE: 100.0% [PASS]
and exits with code 0.
"""

import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent
APP_SRC = PROJECT_ROOT / "app" / "src"
MAIN_JAVA = APP_SRC / "main" / "java" / "com" / "greensteps" / "mobile"
UI_DIR = MAIN_JAVA / "ui"
API_FILE = MAIN_JAVA / "data" / "network" / "GreenStepsApi.java"
RES_DIR = APP_SRC / "main" / "res"
LAYOUT_DIR = RES_DIR / "layout"
DRAWABLE_DIR = RES_DIR / "drawable"
VALUES_DIR = RES_DIR / "values"
MANIFEST_FILE = APP_SRC / "main" / "AndroidManifest.xml"
TEST_RESULTS_DIR = PROJECT_ROOT / "app" / "build" / "test-results" / "testDebugUnitTest"
APK_DEBUG = PROJECT_ROOT / "app" / "build" / "outputs" / "apk" / "debug" / "app-debug.apk"
AAB_RELEASE = PROJECT_ROOT / "app" / "build" / "outputs" / "bundle" / "release" / "app-release.aab"

# Approved 90-5-5 Color Palette (uppercase hex)
APPROVED_COLORS = {
    "#FFFFFF", "#F8FAFC", "#F1F5F9", "#E2E8F0", "#CBD5E1",
    "#0F172A", "#1E293B", "#334155", "#475569", "#64748B", "#94A3B8",
    "#055E44", "#044733", "#10B981", "#ECFDF5", "#D1FAE5",
    "#92400E", "#B45309", "#FEF3C7",
    "#991B1B", "#B91C1C", "#DC2626", "#FEE2E2",
    "#00000000", "#00FFFFFF"
}

APPROVED_RADIUS_TOKENS = {
    "@dimen/gs_radius_container",
    "@dimen/gs_radius_control",
    "@dimen/gs_radius_pill",
    "0dp", "10dp", "12dp", "999dp"
}

# 13 Customer Modules: endpoint substrings required in GreenStepsApi.java
REQUIRED_ENDPOINTS = {
    "M01_Auth_Security": [
        "auth/login", "auth/register", "auth/register/verify-otp", "auth/register/resend-otp",
        "auth/forgot-password/request-otp", "auth/forgot-password/verify-otp", "auth/forgot-password/reset",
        "auth/profile", "auth/change-password", "auth/logout",
        "account/security/overview", "account/security/sessions", "account/security/sessions/revoke-others",
        "account/security/email-change/request", "account/security/email-change/confirm"
    ],
    "M02_Notifications": [
        "notifications/user/{userId}", "notifications/{id}/read", "notifications/user/{userId}/read-all"
    ],
    "M03_Home_Geography_Search": [
        "regions", "provinces", "destinations", "tours/search", "services/search"
    ],
    "M04_Tours_Services_Eco_Reviews": [
        "tours", "tours/{id}", "services", "services/{id}",
        "eco-score/criteria", "eco-score/{targetType}/{targetId}",
        "reviews/tour/{tourId}", "reviews/service/{serviceId}",
        "reviews/tour", "reviews/service", "reviews/{commentId}/like", "reviews/{commentId}/report"
    ],
    "M05_Interactive_Map": [
        "maps/popular-places", "maps/places/search", "maps/places/details/{placeId}", "maps/routes"
    ],
    "M06_Green_Transport": [
        "transport/trips", "transport/trips/{id}", "transport/rentals", "transport/rentals/{id}",
        "transport/emissions/compare", "transport/bookings", "transport/bookings/me",
        "transport/bookings/{id}/cancel"
    ],
    "M07_Local_Food": [
        "food/places", "food/places/{id}", "food/places/{id}/reservations"
    ],
    "M08_Favorites": [
        "favorites", "favorites/{type}/{targetId}"
    ],
    "M09_AI_Chat_ScheduleEditor": [
        "ai/chat", "itineraries/user/{userId}", "itineraries/{id}", "itineraries",
        "itineraries/{id}/clone", "itineraries/{id}/invite", "itineraries/{id}/join", "wallet/pay"
    ],
    "M10_Promotions_Vouchers": [
        "vouchers/my", "vouchers/saved", "vouchers/campaigns/{campaignId}/claim",
        "vouchers/redeem", "vouchers/validate"
    ],
    "M11_Booking_SePay_Lookup_PostBooking": [
        "bookings/quote", "auth/request-checkout-otp", "auth/verify-checkout-otp",
        "bookings", "bookings/{id}", "bookings/lookup/phone", "bookings/cancel",
        "bookings/request-refund", "change-requests",
        "payments/sepay/config", "payments/sepay/create", "payments/sepay/status/{bookingId}"
    ],
    "M12_GreenWallet_v2": [
        "wallet/overview", "wallet/activate", "wallet/deposit", "wallet/withdraw",
        "wallet/transfer", "wallet/points/redeem", "wallet/points/transfer",
        "wallet/methods", "wallet/transactions", "wallet/transaction-status/{txId}"
    ],
    "M13_Community_Media_Challenges": [
        "upload-base64", "community/posts", "community/posts/{id}", "community/posts/saved",
        "community/posts/{id}/like", "community/posts/{id}/unlike", "community/posts/{id}/save",
        "community/posts/{id}/share", "community/posts/{id}/comments",
        "community/comments/{commentId}/helpful", "community/standards", "community/reports",
        "community/challenge/current", "community/leaderboard", "community/hashtags/trending"
    ]
}

FORBIDDEN_ENDPOINTS = [
    "partner/register", "admin/users", "admin/settings", "admin/catalog", "partner/stats"
]

REQUIRED_UI_CLASSES = [
    "SplashActivity", "AuthActivity", "ForgotPasswordActivity", "MainActivity",
    "HomeFragment", "GlobalSearchActivity", "NotificationsActivity",
    "ServiceDetailActivity", "InteractiveMapActivity",
    "TransportActivity", "TransportDetailActivity",
    "LocalFoodActivity", "FoodDetailActivity",
    "ItineraryFragment", "ScheduleEditorActivity", "AiChatActivity",
    "BookingCheckoutActivity", "SepayPaymentActivity", "BookingResultActivity",
    "BookingsFragment", "BookingDetailActivity", "BookingLookupActivity",
    "ProfileFragment", "WalletActivity", "AccountSecurityActivity",
    "FavoritesActivity", "VouchersActivity", "PromotionsActivity",
    "CommunityActivity", "CommunityPostDetailActivity", "HelpCenterActivity"
]

EMOJI_RE = re.compile(
    "[\U0001F300-\U0001FAFF\u2600-\u27BF\u2B50\u2605]"
)


def read_text(p: Path) -> str:
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""


def latest_src_mtime() -> float:
    mtimes = []
    for p in APP_SRC.rglob("*"):
        if p.is_file():
            mtimes.append(p.stat().st_mtime)
    return max(mtimes) if mtimes else 0.0


def check_pillar1_api(failures: list) -> float:
    """Pillar 1: 25 points — Full 13-Module API Declaration + Real UI Invocation + No Admin/Partner Leak."""
    if not API_FILE.exists():
        failures.append("[P1] Missing GreenStepsApi.java")
        return 0.0

    api_txt = read_text(API_FILE)
    ui_java_txt = "\n".join(read_text(p) for p in MAIN_JAVA.rglob("*.java") if p != API_FILE)

    total_eps = sum(len(v) for v in REQUIRED_ENDPOINTS.values())
    found_eps = 0
    for mod, eps in REQUIRED_ENDPOINTS.items():
        for ep in eps:
            if f'"{ep}"' in api_txt:
                found_eps += 1
            else:
                failures.append(f'[P1-API] Missing endpoint "{ep}" ({mod}) in GreenStepsApi.java')

    # Verify declared interface methods are actually invoked somewhere outside GreenStepsApi.java
    declared_methods = re.findall(r"Call<[^>]+>\s+(\w+)\s*\(", api_txt)
    called_methods = 0
    for m in declared_methods:
        if re.search(rf"\.\s*{re.escape(m)}\s*\(", ui_java_txt):
            called_methods += 1
        else:
            failures.append(f"[P1-DEAD-API] GreenStepsApi.{m}() is declared but NEVER called in UI/Repository code")

    call_ratio = (called_methods / len(declared_methods)) if declared_methods else 0.0

    forbidden_clean = True
    for bad in FORBIDDEN_ENDPOINTS:
        if bad in api_txt:
            failures.append(f'[P1-BOUNDARY] Forbidden Admin/Partner endpoint "{bad}" found in GreenStepsApi.java')
            forbidden_clean = False

    ep_score = 17.0 * (found_eps / total_eps)
    call_score = 6.0 * call_ratio if found_eps > 0 else 0.0
    boundary_score = 2.0 if forbidden_clean else 0.0
    return round(ep_score + call_score + boundary_score, 2)


def check_pillar2_screens(failures: list) -> float:
    """Pillar 2: 25 points — Dedicated Native Screens, Manifest Registration, No Crude AlertDialog Forms, No TODOs."""
    existing_java = {p.stem: p for p in UI_DIR.rglob("*.java")} if UI_DIR.exists() else {}
    manifest_txt = read_text(MANIFEST_FILE)

    found_classes = 0
    manifest_ok = 0
    stub_violations = 0
    activity_targets = [c for c in REQUIRED_UI_CLASSES if c.endswith("Activity")]

    for cls in REQUIRED_UI_CLASSES:
        if cls in existing_java:
            found_classes += 1
            cls_txt = read_text(existing_java[cls])
            line_cnt = len([ln for ln in cls_txt.splitlines() if ln.strip()])
            if cls != "SplashActivity" and line_cnt < 55:
                failures.append(
                    f"[P2-SHALLOW] {cls}.java has only {line_cnt} non-empty lines (<55); full native implementation required"
                )
                stub_violations += 1
            if "if (false)" in cls_txt.replace(" ", ""):
                failures.append(f"[P2-CHEAT] {cls}.java contains dead 'if (false)' block!")
                stub_violations += 1
        else:
            failures.append(f"[P2-SCREEN] Missing required native UI class: {cls}.java")

    # Core Trio Deep Verification: Map (OSMDroid + Polyline), Community (Media + Tabs), AI (History + Multi-day)
    if "InteractiveMapActivity" in existing_java:
        mtxt = read_text(existing_java["InteractiveMapActivity"])
        for token in ("MapView", "Marker", "Polyline"):
            if token not in mtxt:
                failures.append(f"[P2-MAP-CORE] InteractiveMapActivity.java missing OSMDroid '{token}' rendering")
                stub_violations += 1

    if "CommunityActivity" in existing_java:
        ctxt = read_text(existing_java["CommunityActivity"])
        if "ActivityResultLauncher" not in ctxt and "ACTION_GET_CONTENT" not in ctxt and "PickVisualMedia" not in ctxt:
            failures.append("[P2-COMMUNITY-CORE] CommunityActivity.java missing real device media picker for upload-base64")
            stub_violations += 1

    if "AiChatActivity" in existing_java:
        atxt = read_text(existing_java["AiChatActivity"])
        if "RecyclerView" not in atxt or "history" not in atxt.lower():
            failures.append("[P2-AI-CORE] AiChatActivity.java must use multi-turn RecyclerView chat with conversation history")
            stub_violations += 1

    for act in activity_targets:
        if f".{act}" in manifest_txt:
            manifest_ok += 1
        else:
            failures.append(f"[P2-MANIFEST] Activity {act} is not registered in AndroidManifest.xml")

    # Anti-slop checks across all UI Java files
    crude_dialog_violations = 0
    for name, path in existing_java.items():
        txt = read_text(path)
        if ("new EditText(" in txt or "new android.widget.EditText(" in txt
                or "new Spinner(" in txt) and "AlertDialog" in txt:
            crude_dialog_violations += 1
            failures.append(
                f"[P2-ANTI-SLOP] {name}.java uses programmatic EditText/Spinner inside AlertDialog! "
                "Replace with dedicated XML BottomSheet or Activity."
            )
        if re.search(r"\b(TODO|FIXME)\b", txt):
            stub_violations += 1
            failures.append(f"[P2-STUB] {name}.java contains unfinished TODO/FIXME")
        if re.search(r"setOnClickListener\(\s*\w+\s*->\s*\{\s*\}\s*\)", txt):
            stub_violations += 1
            failures.append(f"[P2-EMPTY-EVENT] {name}.java has an empty OnClickListener")

    cls_score = 15.0 * (found_classes / len(REQUIRED_UI_CLASSES))
    man_score = 4.0 * (manifest_ok / len(activity_targets))
    dialog_score = 4.0 if crude_dialog_violations == 0 else max(0.0, 4.0 - crude_dialog_violations * 1.5)
    stub_score = 2.0 if stub_violations == 0 else 0.0
    return round(cls_score + man_score + dialog_score + stub_score, 2)


def check_pillar3_uiux(failures: list) -> float:
    """Pillar 3: 25 points — Strict uiuxraw.md + uiuxsubfinal.md Audit on XML Resources."""
    score = 25.0

    # 3.1 Verify colors.xml palette purity
    colors_xml = VALUES_DIR / "colors.xml"
    if not colors_xml.exists():
        failures.append("[P3-COLOR] Missing res/values/colors.xml")
        score -= 5.0
    else:
        ctxt = read_text(colors_xml)
        for hex_col in re.findall(r"#[0-9A-Fa-f]{6,8}\b", ctxt):
            if hex_col.upper() not in APPROVED_COLORS:
                failures.append(f"[P3-PALETTE] Off-palette color {hex_col} in colors.xml (violates 90-5-5 GreenSteps palette)")
                score -= 1.0

    # 3.2 Scan all layout XMLs
    layout_files = list(LAYOUT_DIR.glob("*.xml")) if LAYOUT_DIR.exists() else []
    if not layout_files:
        failures.append("[P3-LAYOUT] No layout XML files found")
        return 0.0

    for lf in layout_files:
        ltxt = read_text(lf)
        # Hardcoded hex in layouts banned
        raw_hexes = re.findall(r'="(#[0-9A-Fa-f]{6,8})"', ltxt)
        if raw_hexes:
            failures.append(f"[P3-HARDCODED-HEX] {lf.name} uses hardcoded hex {raw_hexes[:3]}; use @color/gs_* tokens")
            score -= 1.0

        # Emoji / star symbols in layout XML banned
        if EMOJI_RE.search(ltxt):
            failures.append(f"[P3-EMOJI] {lf.name} contains emoji/symbol characters; use Vector Drawables only")
            score -= 1.5

        # Heavy elevation / card addiction check
        for elev in re.findall(r'(?:cardElevation|elevation)="(\d+)dp"', ltxt):
            if int(elev) > 2:
                failures.append(f"[P3-SHADOW] {lf.name} has heavy elevation={elev}dp (violates hairline/flat calmness rule)")
                score -= 1.0

        # Corner radius consistency
        for rad in re.findall(r'cornerRadius="([^"]+)"', ltxt):
            if rad not in APPROVED_RADIUS_TOKENS:
                failures.append(f'[P3-RADIUS] {lf.name} uses non-standard cornerRadius="{rad}"')
                score -= 1.0

        # Excessive bolding check (> 45% of TextViews in a multi-text layout being bold)
        tv_count = len(re.findall(r"<TextView\b", ltxt))
        bold_count = len(re.findall(r'textStyle="bold"', ltxt))
        if tv_count >= 5 and (bold_count / tv_count) > 0.45:
            failures.append(
                f"[P3-TYPOGRAPHY] {lf.name} overuses bold ({bold_count}/{tv_count} TextViews bold > 45%; violates Typography Restraint)"
            )
            score -= 1.0

        # List item truncation survival check
        if lf.name.startswith("item_"):
            if 'ellipsize="end"' not in ltxt or "maxLines=" not in ltxt:
                failures.append(
                    f"[P3-OVERFLOW] {lf.name} lacks maxLines + ellipsize=\"end\" for long real-world titles"
                )
                score -= 1.0

    # 3.3 Check strings.xml & Java UI for emoji characters
    strings_txt = read_text(VALUES_DIR / "strings.xml")
    if EMOJI_RE.search(strings_txt):
        failures.append("[P3-EMOJI] strings.xml contains emoji/star characters")
        score -= 1.5

    for jf in (UI_DIR.rglob("*.java") if UI_DIR.exists() else []):
        jtxt = read_text(jf)
        if EMOJI_RE.search(jtxt):
            failures.append(f"[P3-EMOJI] {jf.name} contains hardcoded emoji/star character (e.g. '★'); use Vector Drawable")
            score -= 1.5

    # 3.4 Check drawable corner radius consistency
    for df in (DRAWABLE_DIR.glob("*.xml") if DRAWABLE_DIR.exists() else []):
        dtxt = read_text(df)
        for rad in re.findall(r'android:radius="([^"]+)"', dtxt):
            if rad not in APPROVED_RADIUS_TOKENS:
                failures.append(f'[P3-RADIUS] {df.name} uses non-standard radius="{rad}"')
                score -= 1.0

    return round(max(0.0, score), 2)


def check_pillar4_tests(failures: list, src_mtime: float) -> float:
    """Pillar 4: 15 points — >= 15 Passing JUnit Tests & Fresh Test Execution."""
    if not TEST_RESULTS_DIR.exists():
        failures.append("[P4-TEST] Missing JUnit test results; run .\\gradlew.bat test")
        return 0.0

    xml_reports = list(TEST_RESULTS_DIR.glob("TEST-*.xml"))
    if not xml_reports:
        failures.append("[P4-TEST] No TEST-*.xml reports found in testDebugUnitTest")
        return 0.0

    total_tests = 0
    failed_tests = 0
    newest_report_mtime = 0.0

    for rep in xml_reports:
        newest_report_mtime = max(newest_report_mtime, rep.stat().st_mtime)
        try:
            root = ET.parse(rep).getroot()
            total_tests += int(root.attrib.get("tests", 0))
            failed_tests += int(root.attrib.get("failures", 0)) + int(root.attrib.get("errors", 0))
        except Exception as exc:
            failures.append(f"[P4-TEST] Failed parsing {rep.name}: {exc}")

    if failed_tests > 0:
        failures.append(f"[P4-TEST] {failed_tests} unit test(s) FAILED!")
        return 0.0

    fresh = newest_report_mtime >= (src_mtime - 2.0)
    if not fresh:
        failures.append("[P4-STALE-TEST] Unit test results are older than modified source files! Re-run .\\gradlew.bat test")

    count_score = min(10.0, 10.0 * (total_tests / 15.0))
    if total_tests < 15:
        failures.append(f"[P4-COVERAGE] Only {total_tests}/15 required @Test methods found across unit test suite")

    fresh_score = 5.0 if fresh else 0.0
    return round(count_score + fresh_score, 2)


def check_pillar5_artifacts(failures: list, src_mtime: float) -> float:
    """Pillar 5: 10 points — Fresh Debug APK + Release AAB Ready for Real Device & Google Play."""
    score = 0.0
    if APK_DEBUG.exists() and APK_DEBUG.stat().st_size > 1_000_000:
        if APK_DEBUG.stat().st_mtime >= (src_mtime - 2.0):
            score += 5.0
        else:
            failures.append("[P5-STALE-APK] app-debug.apk is older than source code! Run .\\gradlew.bat assembleDebug")
    else:
        failures.append("[P5-APK] Missing or invalid app-debug.apk")

    if AAB_RELEASE.exists() and AAB_RELEASE.stat().st_size > 1_000_000:
        if AAB_RELEASE.stat().st_mtime >= (src_mtime - 2.0):
            score += 5.0
        else:
            failures.append("[P5-STALE-AAB] app-release.aab is older than source code! Run .\\gradlew.bat bundleRelease")
    else:
        failures.append("[P5-AAB] Missing or invalid app-release.aab")

    return round(score, 2)


def main() -> int:
    failures = []
    src_mtime = latest_src_mtime()

    p1 = check_pillar1_api(failures)
    p2 = check_pillar2_screens(failures)
    p3 = check_pillar3_uiux(failures)
    p4 = check_pillar4_tests(failures, src_mtime)
    p5 = check_pillar5_artifacts(failures, src_mtime)

    total = round(p1 + p2 + p3 + p4 + p5, 2)

    print("=" * 72)
    print("GREENSTEPS MOBILE — AUTOMATED 100% REFEREE REPORT")
    print("=" * 72)
    print(f"Pillar 1 (13-Module Web API Inheritance & Wiring): {p1:5.2f} / 25.00")
    print(f"Pillar 2 (Dedicated Native Screens & Anti-Slop)  : {p2:5.2f} / 25.00")
    print(f"Pillar 3 (UI/UX Discipline: uiuxraw/uiuxsubfinal): {p3:5.2f} / 25.00")
    print(f"Pillar 4 (Unit Test Coverage >=15 & Freshness)   : {p4:5.2f} / 15.00")
    print(f"Pillar 5 (Fresh APK + Google Play AAB Artifacts) : {p5:5.2f} / 10.00")
    print("-" * 72)

    if total >= 100.0 and not failures:
        print("TOTAL_SCORE: 100.0% [PASS]")
        print("All 13 customer modules, UI/UX constraints, tests, APK and AAB verified.")
        return 0

    print(f"TOTAL_SCORE: {total:.2f}% [FAIL — DO NOT REPORT GOAL_COMPLETE]")
    print(f"Remaining Issues to Fix ({len(failures)}):")
    for idx, f in enumerate(failures[:60], 1):
        print(f"  {idx:02d}. {f}")
    if len(failures) > 60:
        print(f"  ... and {len(failures) - 60} more issues.")
    print("=" * 72)
    return 1


if __name__ == "__main__":
    sys.exit(main())
