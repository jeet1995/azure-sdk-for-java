# Release History

## 4.0.1-beta.1 (Unreleased)

### Features Added

- Log token and encoded authorization-value byte counts when a managed identity credential returns a token, without logging token contents.

### Other Changes

- Use explicit managed identity authentication when `isManagedIdentityRequired` is enabled, rather than falling back to other credentials through `DefaultAzureCredential`.
