package vn.edu.dhktpm19att.group10.petfood.account;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.NotificationRepository.Notification;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;

/** Admin view of the email outbox (BR19–BR20). Retrying re-sends mail only; it never recreates a user or order. */
@Service
class NotificationService {
    private static final Set<String> STATUSES = Set.of("PENDING", "SENT", "FAILED", "CANCELLED");
    private static final Set<String> TYPES = Set.of("REGISTRATION", "ORDER_PLACED");

    private final AccountAccess access;
    private final NotificationRepository notifications;

    NotificationService(AccountAccess access, NotificationRepository notifications) {
        this.access = access;
        this.notifications = notifications;
    }

    record Page(List<Notification> items, int page, int size, long totalElements, long totalPages) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page list(Authentication auth, String status, String type, int page, int size) {
        access.requireActiveAdmin(auth);
        // An empty filter from a form (status=) means "no filter", not an invalid value.
        if (status != null && status.isBlank()) status = null;
        if (type != null && type.isBlank()) type = null;
        if (page < 0 || size < 1 || size > 100 || (status != null && !STATUSES.contains(status))
                || (type != null && !TYPES.contains(type))) {
            throw new ApiException(400, "INVALID_QUERY", "Bộ lọc hoặc phân trang không hợp lệ.");
        }
        long total = notifications.count(status, type);
        var items = notifications.search(status, type, size, (long) page * size).stream()
                .map(NotificationService::masked).toList();
        return new Page(items, page, size, total, total / size + (total % size == 0 ? 0 : 1));
    }

    @Transactional
    public Notification retry(Authentication auth, String id) {
        access.requireActiveAdmin(auth);
        if (!id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) throw missing();
        UUID notification = UUID.fromString(id);
        String status = notifications.lockStatus(notification).orElseThrow(NotificationService::missing);
        if (!"FAILED".equals(status)) {
            throw new ApiException(409, "NOTIFICATION_NOT_FAILED", "Chỉ gửi lại được email đã thất bại.");
        }
        notifications.resetForRetry(notification);
        return masked(notifications.find(notification));
    }

    /** Shows enough to recognise the recipient without exposing the full address. */
    static String mask(String email) {
        if (email == null) return null;
        int at = email.indexOf('@');
        if (at <= 0) return "***";
        return email.charAt(0) + "***" + email.substring(at);
    }

    private static Notification masked(Notification n) {
        return new Notification(n.id(), n.type(), n.status(), n.attempts(), n.nextAttemptAt(), n.createdAt(),
                n.sentAt(), n.orderCode(), mask(n.recipient()));
    }

    private static ApiException missing() {
        return new ApiException(404, "NOTIFICATION_NOT_FOUND", "Không tìm thấy email.");
    }
}
