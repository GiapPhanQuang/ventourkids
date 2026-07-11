# SQL tham chiếu

Các file trong thư mục này không nằm trên runtime classpath và không được ứng dụng tự động thực thi.

- Hibernate `ddl-auto: update` quản lý schema từ JPA entity khi ứng dụng khởi động.
- Chỉ chạy từng file SQL khi đã xác định đúng nhu cầu và đã sao lưu database.
- Không chạy hàng loạt toàn bộ thư mục: một số file là lịch sử thiết kế hoặc có cùng số phiên bản.
- Với nhóm AI chatbot, dùng `scripts/apply-ai-chatbot-migrations.ps1` để chạy danh sách file đã chọn.
