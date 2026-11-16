# Contributing to ArchOS App Icon Switcher

Thank you for your interest in contributing to **ArchOS App Icon Switcher**! Whether you are reporting a bug, proposing a new feature, or submitting a pull request, your contributions are welcome.

---

## Repository Branch Structure

This repository uses two primary branches:

1. **`plugin` branch**:
   Contains the source code for all published artifacts:
   - `:archos-appicon` — Core Android runtime library (`io.oliverapps:archos-appicon`)
   - `:archos-appicon-compose` — Jetpack Compose UI companion library (`io.oliverapps:archos-appicon-compose`)
   - `archos-plugin-appicon` — Android Gradle Plugin composite build (`io.oliverapps.archos-plugin-appicon`)
2. **`demo` branch**:
   Contains the standalone reference Android application demonstrating integration with Jetpack Compose, Material 3, Hilt, and `WorkManager`.

---

## Local Development Workflow

### 1. Building & Testing the Libraries and Gradle Plugin (`plugin` branch)

Check out the `plugin` branch to work on the runtime libraries or the Gradle plugin:

```bash
git checkout plugin
```

Run the Gradle plugin unit and functional test suite:

```bash
./gradlew :archos-plugin-appicon:test
```

Publish `archos-appicon`, `archos-appicon-compose`, and `archos-plugin-appicon` to your local Maven repository (`~/.m2/repository`):

```bash
./gradlew publishToMavenLocal
```

### 2. Testing Changes in the Demo App (`demo` branch)

After running `./gradlew publishToMavenLocal` on the `plugin` branch, switch to the `demo` branch to test your changes in the sample app:

```bash
git checkout demo
./gradlew :app:assembleDebug
```

---

## Pull Request Guidelines

1. **Target the right branch**:
   - Open PRs for library or Gradle plugin changes against the **`plugin`** branch.
   - Open PRs for demo app changes against the **`demo`** branch.
2. **Keep Documentation in Sync**:
   - If you change any DSL property, public method, or artifact coordinates, always update `README.md` accordingly.
3. **Preserve Comments & KDoc**:
   - Maintain existing KDoc and explanatory code comments, and document any new public APIs clearly.
4. **Add Tests**:
   - When modifying manifest transformation (`ManifestIconTransformer`) or code generation (`GenerateAppIconsRegistryTask`), add or update unit tests in `archos-plugin-appicon/src/test/`.

---

## License

By contributing to **ArchOS App Icon Switcher**, you agree that your contributions will be licensed under the [Apache License, Version 2.0](LICENSE).
