package com.hep.qa.user;

import com.hep.qa.common.ApiException;
import com.hep.qa.common.PageParams;
import com.hep.qa.common.PageResult;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.UserContext;
import com.hep.qa.user.dto.UserCreateRequest;
import com.hep.qa.user.dto.UserUpdateRequest;
import com.hep.qa.user.dto.UserView;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户管理业务：分页查询、新建、修改、删除、重置密码。
 *
 * <p>内置安全约束：不能修改自己的角色/状态、不能删除自己、
 * 系统必须始终保留至少一个启用的管理员。</p>
 */
@Service
public class UserService {

    private static final String ROLE_ADMIN = "admin";

    private static final String ROLE_USER = "user";

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResult<UserView> page(Integer page, Integer size, String keyword) {
        int currentPage = PageParams.page(page);
        int pageSize = PageParams.size(size);
        long total = userRepository.count(keyword);
        List<UserEntity> rows = userRepository.page(
                keyword, PageParams.offset(currentPage, pageSize), pageSize);
        return new PageResult<UserView>(total, toViews(rows));
    }

    /**
     * 新建用户：管理员设置初始密码，用户首次登录必须修改密码。
     */
    public UserView create(UserCreateRequest request) {
        String username = request.getUsername().trim();
        if (userRepository.findByUsername(username) != null) {
            throw new ApiException(400, "用户名已存在");
        }

        LocalDateTime now = LocalDateTime.now();
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setDisplayName(request.getDisplayName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRoleCode(normalizeRole(request.getRole()));
        user.setStatus(1);
        user.setMustChangePassword(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        try {
            userRepository.insert(user);
        } catch (DuplicateKeyException ex) {
            // 并发创建同名用户时唯一索引兜底，保持与前置校验一致的错误语义
            throw new ApiException(400, "用户名已存在");
        }
        return UserView.from(user);
    }

    public UserView update(long id, UserUpdateRequest request) {
        CurrentUser current = UserContext.require();
        UserEntity target = userRepository.findById(id);
        if (target == null) {
            throw new ApiException(404, "用户不存在");
        }

        String newRole = request.getRole() == null
                ? target.getRoleCode()
                : normalizeRole(request.getRole());
        int newStatus = request.getStatus() == null
                ? target.getStatus()
                : request.getStatus().intValue();

        boolean roleChanged = !newRole.equals(target.getRoleCode());
        boolean statusChanged = newStatus != target.getStatus();
        if (id == current.getId() && (roleChanged || statusChanged)) {
            throw new ApiException(400, "不能修改自己的角色或状态");
        }

        boolean losingActiveAdmin = isActiveAdmin(target)
                && (!ROLE_ADMIN.equals(newRole) || newStatus != 1);
        if (losingActiveAdmin && userRepository.countActiveAdmins() <= 1L) {
            throw new ApiException(400, "系统必须保留至少一个启用的管理员");
        }

        userRepository.updateProfile(id, request.getDisplayName().trim(), newRole, newStatus);
        return UserView.from(userRepository.findById(id));
    }

    public void delete(long id) {
        CurrentUser current = UserContext.require();
        UserEntity target = userRepository.findById(id);
        if (target == null) {
            throw new ApiException(404, "用户不存在");
        }
        if (id == current.getId()) {
            throw new ApiException(400, "不能删除当前登录账号");
        }
        if (isActiveAdmin(target) && userRepository.countActiveAdmins() <= 1L) {
            throw new ApiException(400, "系统必须保留至少一个启用的管理员");
        }
        userRepository.deleteById(id);
    }

    /**
     * 重置密码：写入新 hash 并强制用户下次登录修改密码。
     */
    public void resetPassword(long id, String newPassword) {
        UserEntity target = userRepository.findById(id);
        if (target == null) {
            throw new ApiException(404, "用户不存在");
        }
        userRepository.updatePassword(id, passwordEncoder.encode(newPassword), true);
    }

    private static boolean isActiveAdmin(UserEntity user) {
        return ROLE_ADMIN.equals(user.getRoleCode()) && user.getStatus() == 1;
    }

    private static String normalizeRole(String role) {
        if (role == null || role.trim().isEmpty()) {
            return ROLE_USER;
        }
        String normalized = role.trim();
        if (!ROLE_ADMIN.equals(normalized) && !ROLE_USER.equals(normalized)) {
            throw new ApiException(400, "角色只能是 admin 或 user");
        }
        return normalized;
    }

    private static List<UserView> toViews(List<UserEntity> rows) {
        List<UserView> views = new ArrayList<UserView>(rows.size());
        for (UserEntity row : rows) {
            views.add(UserView.from(row));
        }
        return views;
    }
}
