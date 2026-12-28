"""Heuristic API24 guard for scoped overnight sources, not a whole-app API audit."""
from pathlib import Path
import re
import sys
root=Path(__file__).resolve().parents[1]/"app"/"src"/"main"/"java"
names={
"SavedSearchLogic","SavedSearchStore","FavoriteComparison","FavoriteCollections",
"FavoriteCollectionDialog","FavoriteComparisonDialog","MapResultsLogic","RouteExportLogic",
"DayRouteOptimizer","ScheduleHealthLogic","HelpGuideCatalog","TripDocumentsActivity",
"TripDocumentRules","TripCalendar","TripExpenseCsv","TripWidgetConfigureActivity",
"TripWidgetLogic","TripWidgetProvider","TripReminderRules","TripReminders","TripGroupOutbox",
"FormerGuestRecoveryStore","FormerGuestRecoveryActivity","TripExternalBooking","TripExternalBookingsActivity",
"CompassActivity","CompassMath","CompassRoseView","TripWeatherActivity","TripWeatherForecast",
"OpenMeteoWeatherClient","LocalItineraryClone","LocalDraftOwnership",
"TripOverviewActivity","GlobalSearchActivity","TripBudgetAlerts","TripBudgetAlertRules","CatalogSortLogic"
}
patterns={
 "Java 9 collection factory / Android 30+":r"\b(?:List|Map|Set)\.of\s*\(",
 "Java 10 copy factory / Android 31+":r"\b(?:List|Map|Set)\.copyOf\s*\(",
 "String.isBlank / Android 33+":r"\.isBlank\s*\(\s*\)",
 "String.join / Android 26+":r"\bString\.join\s*\(",
 "java.time or java.nio.file / Android 26+":r"\bjava\.(?:time|nio\.file)\b",
 "InputStream newer API / Android 33+":r"\.(?:readAllBytes|transferTo)\s*\("
}
issues=[]
seen=set()
for path in sorted(root.rglob("*.java")):
    if path.stem not in names:continue
    seen.add(path.stem)
    text=path.read_text(encoding="utf-8-sig")
    # Keep line numbers while removing block comments; this is intentionally heuristic.
    text=re.sub(r"/\*.*?\*/",lambda m:"\n"*m.group(0).count("\n"),text,flags=re.S)
    for i,line in enumerate(text.splitlines(),1):
        if line.lstrip().startswith("//"):continue
        for label,pattern in patterns.items():
            if re.search(pattern,line):issues.append((path.name,i,label))
for name,line,label in issues:print(f"{name}:{line}: {label}")
if issues:
    print(f"Review {len(issues)} scoped potential incompatibilities; no files rewritten.")
    sys.exit(1)
print(f"Scoped API24 heuristic passed on {len(seen)} files; real API24 device still required.")
