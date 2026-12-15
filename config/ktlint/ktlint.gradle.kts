// Ktlint configuration for Kinaavi
// Run with: ./gradlew ktlintCheck

plugins {
    id("org.jlleitschuh.gradle.ktlint") version "12.0.0"
}

ktlint {
    version = "1.2.1"
    android = true
    outputToConsole = true
    reporters = ["plain", "checkstyle"]
    reportersDir = file("$buildDir/reports/ktlint")
    ruleSets = [
        "standard",
        "experimental"
    ]
    disabledRules = [
        "no-wildcard-imports",  // Some modules use wildcard imports intentionally
        "max-line-length"       // We use 120 chars, but this rule is too strict
    ]
}

tasks.named("ktlintCheck") {
    reports {
        html.enabled = true
        checkstyle.enabled = true
    }
}