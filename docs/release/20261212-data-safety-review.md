# 톡술래 비공개 테스트 공개 정보 점검

2026년 12월 12일 확인. 이 문서는 제출 전 대조표입니다. Play Console 신고 내용이나 운영 상태를 변경하지 않습니다.

## 등록정보와 앱

- 앱 로그인과 설정에 연결된 [최신 개인정보처리방침](https://github.com/hebi10/TalkSullae/blob/main/docs/privacy-policy.md) 및 [계정 삭제 안내](https://github.com/hebi10/TalkSullae/blob/main/docs/privacy-policy.md#account-deletion)를 병합 후 로그인하지 않은 브라우저로 확인합니다. 기존 스토어의 초기 커밋 고정 링크와 비교합니다.
- 앱 내 약관 안내는 `functions/src/serviceNoticeCatalog.json`에 있습니다. 현재 알림 선택, 90일·7일 정리 대상, 채팅과 게임 제출·결과, 정책 확인 기록을 안내합니다. 문서 확인과 알림 동의를 구분합니다.
- 비공개 테스트에 제공할 버전에서 익명 대화, 라이어 투표, 정체 공개, 게임 목록, 초대, 친구방 순서로 캡처와 문구를 비교합니다. 실제 계정과 초대 코드를 노출하지 않습니다.

## 데이터 보안 원본 설문 대조

| 실제 처리 | Play에서 대조할 항목 | 검증 근거 |
| --- | --- | --- |
| 본문과 작성 정보가 방·게임 서버에 저장됨 | 메시지의 기타 인앱 메시지, 수집·목적·선택 여부 | chatService, identityChatService, liarChatService, forbiddenChatService |
| 닉네임, Google 계정 정보와 식별자 | 개인정보의 이름·이메일·사용자 ID | Firebase Authentication, userProfile |
| 채팅 외 방·투표·승패와 신고 기록 | 앱 활동의 앱 상호작용과 기타 사용자 제작 콘텐츠 | roomService, sessionService, recordService, safetyReport |
| 선택형 알림, 서비스 보호 | 기기 또는 기타 ID와 실제 사용 중인 SDK의 추가 데이터 | pushService, App Check, 기기 알림 설정 |

방 참여자가 직접 선택한 전달, 서비스 제공업체 처리 등은 공유에 해당하는지 실제 전송처와 목적에 따라 판단합니다. 수집·공유·필수 여부, 암호화, 삭제 요청 답변은 설치본과 운영 설정을 확인한 뒤 확정합니다. 만료 시각과 실제 삭제 완료 시각을 구별하며 신고 증거와 지난 버전 데이터는 별도로 확인합니다.

## 확인 링크

- [스토어](https://play.google.com/store/apps/details?id=com.hebi.talksullae) 및 [데이터 보안](https://play.google.com/store/apps/datasafety?id=com.hebi.talksullae)
- [Google Play 데이터 보안 안내](https://support.google.com/googleplay/android-developer/answer/10787469?hl=ko)
- [계정 삭제 안내](https://support.google.com/googleplay/android-developer/answer/13327111?hl=ko)
