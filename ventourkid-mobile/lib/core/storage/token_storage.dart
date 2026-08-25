abstract interface class TokenStorage {
  Future<void> saveAccessToken(String token);

  Future<String?> getAccessToken();

  Future<void> saveRefreshToken(String token);

  Future<String?> getRefreshToken();

  Future<void> clearTokens();

  Future<String?> getUserRole();

  Future<String?> getAccountId();

  Future<String?> getPhoneNumber();

  /// Whether the stored session can plausibly still be used — checked purely
  /// locally (access token `exp` claim, falling back to refresh-token
  /// presence), no network call. Route guards must use this instead of a
  /// server round-trip: "couldn't reach the server" is not evidence of
  /// "logged out", and treating it that way force-logs-out users mid-flow
  /// during ordinary connectivity gaps (e.g. offline attendance in the field).
  Future<bool> hasUsableSession();
}
