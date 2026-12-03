package vn.edu.dhktpm19att.group10.petfood.account;

import java.util.ArrayList;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.dhktpm19att.group10.petfood.account.AccountDtos.UserResponse;
import vn.edu.dhktpm19att.group10.petfood.common.ApiException;
import vn.edu.dhktpm19att.group10.petfood.common.PageResponse;

/** Admin user management (F08, BR08–BR09). Email and role stay read-only in v1. */
@Service
class AdminUserService {
    private static final Set<String> STATUSES = Set.of("ACTIVE", "LOCKED");
    private static final Set<String> ROLES = Set.of("CUSTOMER", "ADMIN");
    private static final Set<String> WRITABLE = Set.of("displayName", "phone", "status", "version");

    private final AccountAccess access;
    private final AccountRepository accounts;
    private final NotificationRepository notifications;

    AdminUserService(AccountAccess access, AccountRepository accounts, NotificationRepository notifications) {
        this.access = access;
        this.accounts = accounts;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<UserResponse> list(Authentication auth, String q, String status, String role, int page, int size) {
        access.requireActiveAdmin(auth);
        // An empty filter from a form (status=) means "no filter", not an invalid value.
        if (status != null && status.isBlank()) status = null;
        if (role != null && role.isBlank()) role = null;
        if (page < 0 || size < 1 || size > 100 || q.length() > 254
                || (status != null && !STATUSES.contains(status)) || (role != null && !ROLES.contains(role))) {
            throw new ApiException(400, "INVALID_QUERY", "Bộ lọc hoặc phân trang không hợp lệ.");
        }
        long total = accounts.count(q, status, role);
        var items = accounts.search(q, status, role, size, (long) page * size);
        return PageResponse.of(items, UserResponse::from, page, size, total);
    }

    @Transactional(readOnly = true)
    public UserResponse detail(Authentication auth, String id) {
        access.requireActiveAdmin(auth);
        return find(userId(id));
    }

    @Transactional
    public UserResponse update(Authentication auth, String id, JsonNode body) {
        long admin = access.requireActiveAdmin(auth);
        long target = userId(id);
        if (body == null || !body.isObject()) throw invalid("Nội dung cập nhật phải là object JSON.");
        var fields = new ArrayList<String>();
        body.fieldNames().forEachRemaining(fields::add);
        for (String field : fields) {
            // Whitelist: email, role, password or any other field cannot be mass-assigned (AC33).
            if (!WRITABLE.contains(field)) throw invalid("Không được cập nhật trường " + field + ".");
        }
        JsonNode version = body.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
            throw invalid("Thiếu version hợp lệ.");
        }

        var current = accounts.lock(target).orElseThrow(AdminUserService::missing);
        if (current.version() != version.longValue()) {
            throw new ApiException(409, "VERSION_CONFLICT", "Tài khoản đã thay đổi. Hãy tải lại.");
        }
        String displayName = current.displayName();
        if (body.has("displayName")) {
            JsonNode value = body.get("displayName");
            if (!value.isTextual() || value.asText().isBlank() || value.asText().strip().length() > 120) {
                throw invalid("Tên hiển thị phải có từ 1 đến 120 ký tự.");
            }
            displayName = value.asText().strip();
        }
        String phone = current.phone();
        if (body.has("phone")) {
            JsonNode value = body.get("phone");
            if (value.isNull() || (value.isTextual() && value.asText().isBlank())) {
                phone = null;
            } else if (value.isTextual() && value.asText().strip().matches("[+0-9][0-9 ()-]{7,19}")) {
                phone = value.asText().strip();
            } else {
                throw invalid("Số điện thoại không hợp lệ.");
            }
        }
        String status = current.status();
        if (body.has("status")) {
            JsonNode value = body.get("status");
            if (!value.isTextual() || !STATUSES.contains(value.asText())) throw invalid("Trạng thái không hợp lệ.");
            status = value.asText();
        }
        if ("LOCKED".equals(status) && !"LOCKED".equals(current.status()) && "ADMIN".equals(current.role())) {
            protectAdmin(admin, target);
        }
        accounts.update(target, displayName, phone, status);
        return find(target);
    }

    @Transactional
    public void delete(Authentication auth, String id) {
        long admin = access.requireActiveAdmin(auth);
        long target = userId(id);
        var current = accounts.lock(target).orElseThrow(AdminUserService::missing);
        if ("ADMIN".equals(current.role())) protectAdmin(admin, target);
        // The account row is locked, so a checkout for this user cannot commit between this check and the delete.
        if (accounts.countOrders(target) > 0) {
            throw new ApiException(409, "USER_HAS_ORDERS", "Tài khoản đã có đơn hàng (kể cả đơn hủy) nên chỉ có thể khóa.");
        }
        notifications.cancelPendingFor(target);
        accounts.delete(target);
    }

    /** Never lock or delete yourself, nor leave the store without an ACTIVE admin. */
    private void protectAdmin(long admin, long target) {
        if (admin == target) {
            throw new ApiException(409, "ADMIN_PROTECTED", "Không thể khóa hoặc xóa chính tài khoản đang dùng.");
        }
        if (accounts.lockActiveAdmins().stream().noneMatch(other -> other != target)) {
            throw new ApiException(409, "ADMIN_PROTECTED", "Phải còn ít nhất một quản trị viên đang hoạt động.");
        }
    }

    private UserResponse find(long id) {
        return accounts.findUser(id).map(UserResponse::from).orElseThrow(AdminUserService::missing);
    }

    private static long userId(String id) {
        if (!id.matches("[1-9][0-9]{0,18}")) throw missing();
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException outOfRange) {
            throw missing();
        }
    }

    private static ApiException missing() {
        return new ApiException(404, "USER_NOT_FOUND", "Không tìm thấy tài khoản.");
    }

    private static ApiException invalid(String message) {
        return new ApiException(422, "INVALID_INPUT", message);
    }
}
