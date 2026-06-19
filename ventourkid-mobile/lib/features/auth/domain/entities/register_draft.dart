class RegisterDraft {
  const RegisterDraft({
    required this.phoneNumber,
    required this.fullName,
    required this.password,
    this.email,
  });

  final String phoneNumber;
  final String fullName;
  final String password;
  final String? email;
}
