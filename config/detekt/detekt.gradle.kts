// Detekt configuration for Kinaavi
// Run with: ./gradlew detekt

detekt {
    toolVersion = "1.23.6"
    config = files("$projectDir/config/detekt/detekt.yml")
    baseline = file("$projectDir/config/detekt/baseline.xml")
    buildUponDefaultConfig = true
    allRules = true
    consoleReports {
        html.enabled = true
        txt.enabled = true
        sarif.enabled = true
    }
}

tasks.named("detekt") {
    reports {
        html.required.set(true)
        txt.required.set(true)
        sarif.required.set(true)
    }
}