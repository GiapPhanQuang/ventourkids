# Parent / Field SMS Invitation — QA & Ops Notes (WP9)

## Apply SQL

Manual apply (repo uses `ddl-auto: none`):

```bash
# From a DB client connected to the target environment
\i 05-Development/ventourkid-api/database/sql-reference/V55__parent_invitations.sql
```

Verify:

```sql
SELECT column_name FROM information_schema.columns
WHERE table_name = 'accounts'
  AND column_name IN ('must_change_password', 'invitation_activated_at');

SELECT to_regclass('public.parent_invitations');
SELECT to_regclass('public.trip_field_grants');

SELECT column_name FROM information_schema.columns
WHERE table_name = 'attendance_sessions'
  AND column_name = 'operation_vehicle_id';
```

## Config

| Property | Env | Default |
| --- | --- | --- |
| `app.parent-invitation.public-base-url` | `PARENT_INVITE_PUBLIC_BASE_URL` | `https://app.ventourkids.local` |
| `app.parent-invitation.ttl-hours` | `PARENT_INVITE_TTL_HOURS` | `72` |
| `app.parent-invitation.challenge-ttl-seconds` | `PARENT_INVITE_CHALLENGE_TTL_SECONDS` | `900` |
| `app.parent-invitation.sms-template` | `PARENT_INVITE_SMS_TEMPLATE` | guardian Track A; contains `{url}` |
| `app.parent-invitation.field-sms-template` | `PARENT_INVITE_FIELD_SMS_TEMPLATE` | field Track B; contains `{url}` |
| `app.parent-invitation.sms-obfuscate-url` | `PARENT_INVITE_SMS_OBFUSCATE_URL` | `true` — SMS uses `host . tld/path` (no `https://`) |
| `app.parent-invitation.expiry-cron` | — | `0 15 * * * *` (hourly) |
| `sms.gateway.url` / `sms.gateway.token` | `SMS_GATEWAY_*` | **required** for invite SMS |

Invitation SMS links are `{public-base-url}/invite/{token}`.

## Expiry / revoke behavior

1. **Invitation TTL (72h):** accept path lazily marks `PENDING` → `EXPIRED` when past `expires_at`.
2. **Scheduled job:** `InvitationExpiryJob` hourly expires overdue `parent_invitations` and `trip_field_grants`.
3. **Plan end:** `OperationPlanStateMachineImpl` calls `TripFieldGrantService.expireAllForPlan` on `COMPLETED` / `CANCELLED`.
4. **Resend:** previous `PENDING` token for same account+plan+kind is `REVOKED` before issuing a new token.
5. **Runtime grant check:** `TripFieldGrantService.hasActive` also rejects grants with `expires_at <= now`.

## Deep link ops (sideloaded APK — không CH Play / App Store)

Phân phối app bằng **file APK**. Không dựa vào Android App Links verified / Universal Links.

### Luồng khuyến nghị

1. SMS vẫn gửi **HTTPS landing**: `{public-base-url}/invite/{token}`
2. Landing trên điện thoại:
   - Thử mở custom scheme `ventourkids://invite/{token}`
   - Nút **Tải APK** (policy `MOBILE_APK_DOWNLOAD_URL`, do Admin cấu hình)
3. App bắt URI → màn accept → set-password

### Android manifest

- Custom scheme (chính): `ventourkids://invite/{token}`
- HTTPS intent **không** `autoVerify` (sideload không verify Digital Asset Links ổn định)
- Package: `com.ventourkids.app`

### Cấu hình web

| Env | Mục đích |
| --- | --- |
| `MOBILE_APK_DOWNLOAD_URL` | URL HTTPS file `.apk` (CDN / S3 / internal download), cấu hình tại Admin → System Configuration |
| `PARENT_INVITE_PUBLIC_BASE_URL` | Origin của landing HTTPS trong SMS |

### iOS

MVP hiện tại: Android APK. iOS (nếu có sau) cần TestFlight / enterprise / MDM — không nằm trong sideload APK này.

### Web fallback

Desktop: `InviteLandingPage` hướng dẫn tải APK + mở trên điện thoại. Set-password **chỉ trong app**.

## QA smoke script

### Track A — Guardian

1. School Rep / Sales / Ops / TM mở `/students`, chọn booking có `operation_plan`, chọn HS có SĐT.
2. **Mời phụ huynh** → toast summary; badge `INVITED`.
3. Cùng SĐT 2 HS → 1 SMS, 2 TRIP links.
4. Parent đã active cùng SĐT → `LINKED_EXISTING_ACTIVE`, **không** SMS set-password.
5. Mở SMS link trên điện thoại → accept → set password → vào parent dashboard.
6. Login trước khi activate → bị chặn (`AUTH_MUST_ACTIVATE_INVITATION` / must change password).
7. Gửi lại trên account chưa activate → `RESENT`; token cũ không dùng được.

### Track B — Field adult

1. Tab **GV / PH đi kèm**, chọn `TEACHER` hoặc `ACCOMPANYING_PARENT` có SĐT.
2. Invite → account + `trip_field_grants` ACTIVE với capabilities:
   - `LIVESTREAM_VIEW`, `LIVESTREAM_PUBLISH`, `ATTENDANCE_OPERATE`, `MEDIA_UPLOAD`
3. Activate giống Track A; TEACHER landing → face attendance.
4. Start livestream trên xe A khi đã LIVE → người 2 bị `LIV_ALREADY_LIVE_ON_VEHICLE`.
5. End stream → người 2 start được.
6. Attendance start cùng `operationVehicleId` → join cùng OPEN session.
7. Complete/cancel plan → grants `EXPIRED`.

### Negative

- Role PARENT không invite được (403).
- Accept token hết hạn / revoked / used → đúng mã `AUTH_INVITE_*`.
- Challenge JWT không gọi được API parent thường (filter reject `typ=INVITE_SET_PASSWORD`).
- SMS gateway unset → invite fail loudly (không silent skip).

## Curl examples

```bash
# Staff invite (Bearer staff JWT)
curl -s -X POST "$API/api/v1/operation-plans/$PLAN_ID/parent-invitations" \
  -H "Authorization: Bearer $STAFF_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"rosterStudentIds":["'"$STUDENT_ID"'"]}'

# Accept (public)
curl -s -X POST "$API/api/v1/auth/invitations/accept" \
  -H "Content-Type: application/json" \
  -d '{"token":"'"$RAW_TOKEN"'"}'

# Set password (public + challenge)
curl -s -X POST "$API/api/v1/auth/invitations/set-password" \
  -H "Content-Type: application/json" \
  -H "X-Device-Id: qa-device-1" \
  -d '{"challengeToken":"'"$CHALLENGE"'","newPassword":"Secret1!","confirmPassword":"Secret1!"}'
```

## Known follow-ups (not blockers for WP9)

- Full unit matrix §16 still thin (invite service + activation tests).
- Field SMS uses `field-sms-template` / `PARENT_INVITE_FIELD_SMS_TEMPLATE`.
- iOS Universal Links pending ios target in mobile repo.
