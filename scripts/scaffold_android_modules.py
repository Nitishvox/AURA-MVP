"""Generate repetitive Gradle module files for the AURA Android app."""
from __future__ import annotations

from pathlib import Path

ANDROID = Path(__file__).resolve().parents[1] / "android"

FEATURES = [
    "onboarding", "dashboard", "assistant", "progress", "learning", "wellness", "food", "hydration",
    "exercise", "sleep", "schedule", "research", "settings",
]

HEADER = """plugins {{
{plugins}
}}

android {{
    namespace = "{namespace}"
    compileSdk = 34

    defaultConfig {{
        minSdk = 26
    }}
    compileOptions {{
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }}
    kotlinOptions {{
        jvmTarget = "17"
    }}
{build_features}
}}

dependencies {{
{dependencies}
}}
"""

COMPOSE_DEPS = """    implementation(project(":core:common"))
    implementation(project(":core:design-system"))
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")"""


def compose_module(
    path: Path,
    namespace: str,
    build_features: bool = True,
    deps: str = COMPOSE_DEPS,
    use_compose_plugin: bool = True,
    use_ksp: bool = False,
) -> None:
    path.mkdir(parents=True, exist_ok=True)
    manifest = path / "src" / "main" / "AndroidManifest.xml"
    manifest.parent.mkdir(parents=True, exist_ok=True)
    manifest.write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" />\n', encoding="utf-8")
    plugins = (
        '    id("com.android.library")\n'
        '    id("org.jetbrains.kotlin.android")'
    )
    if use_compose_plugin:
        plugins += '\n    id("org.jetbrains.kotlin.plugin.compose")'
    if use_ksp:
        plugins += '\n    id("com.google.devtools.ksp")'
    content = HEADER.format(
        plugins=plugins,
        namespace=namespace,
        build_features="    buildFeatures {\n        compose = true\n    }\n" if (use_compose_plugin and build_features) else "",
        dependencies=deps,
    )
    (path / "build.gradle.kts").write_text(content, encoding="utf-8")


def main() -> None:
    # Core design-system
    compose_module(ANDROID / "core" / "design-system", "com.aura.core.designsystem", deps="""    implementation(project(":core:common"))
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")""")

    # Feature modules
    for feature in FEATURES:
        extra = '\n    implementation(project(":core:database"))' if feature == "food" else ""
        compose_module(ANDROID / "feature" / feature, f"com.aura.feature.{feature.replace('-', '')}", deps=COMPOSE_DEPS + extra)

    # core:database
    db = ANDROID / "core" / "database"
    compose_module(db, "com.aura.core.database", build_features=False, use_compose_plugin=False, use_ksp=True, deps="""    implementation(project(":core:common"))
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    ksp("androidx.room:room-compiler:2.6.1")""")

    # core:security
    sec = ANDROID / "core" / "security"
    sec.mkdir(parents=True, exist_ok=True)
    (sec / "src" / "main").mkdir(parents=True, exist_ok=True)
    (sec / "src" / "main" / "AndroidManifest.xml").write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" />\n', encoding="utf-8")
    (sec / "build.gradle.kts").write_text(HEADER.format(
        plugins='    id("com.android.library")\n    id("org.jetbrains.kotlin.android")',
        namespace="com.aura.core.security", build_features="",
        dependencies='    implementation("androidx.core:core-ktx:1.13.1")',
    ), encoding="utf-8")

    # core:network
    net = ANDROID / "core" / "network"
    net.mkdir(parents=True, exist_ok=True)
    (net / "src" / "main").mkdir(parents=True, exist_ok=True)
    (net / "src" / "main" / "AndroidManifest.xml").write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" />\n', encoding="utf-8")
    (net / "build.gradle.kts").write_text(HEADER.format(
        plugins='    id("com.android.library")\n    id("org.jetbrains.kotlin.android")',
        namespace="com.aura.core.network", build_features="",
        dependencies='    implementation(project(":core:common"))\n    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")',
    ), encoding="utf-8")

    # core:voice
    compose_module(ANDROID / "core" / "voice", "com.aura.core.voice", build_features=False, use_compose_plugin=False, deps="""    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")""")

    # core:notifications
    compose_module(ANDROID / "core" / "notifications", "com.aura.core.notifications", build_features=False, use_compose_plugin=False, deps="""    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")""")

    print("Scaffolded Android module build files.")


if __name__ == "__main__":
    main()
