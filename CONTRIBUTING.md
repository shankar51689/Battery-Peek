# Contributing to Battery Peek

Only the owner can merge into `main`. Everyone else sends a pull request.

1. Fork the repository and make a branch for your change.
2. Keep each pull request to one change.
3. Run the checks:

   ```sh
   ./gradlew :app:testDebugUnitTest :app:lintRelease
   ```

4. Open a pull request to `main`. Say what changed and why, and add a screenshot if it can be seen on the screen.
5. The owner reviews it, may ask for changes, and merges it if it fits the app.

For a big change, open an issue first so we can agree on the idea before you write the code.

Never commit signing keys, passwords, `keystore.properties` or `local.properties`.
