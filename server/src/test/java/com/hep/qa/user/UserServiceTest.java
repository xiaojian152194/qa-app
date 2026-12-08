package com.hep.qa.user;

import com.hep.qa.common.ApiException;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.UserContext;
import com.hep.qa.user.dto.UserCreateRequest;
import com.hep.qa.user.dto.UserUpdateRequest;
import com.hep.qa.user.dto.UserView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * UserService 单元测试：重点覆盖「最后一个启用管理员」等无法在共享 H2 上安全构造的约束。
 */
class UserServiceTest {

    private UserRepository userRepository;

    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        userService = new UserService(userRepository, passwordEncoder);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void createRejectsDuplicateUsername() {
        when(userRepository.findByUsername("dup@inspur.com"))
                .thenReturn(user(1L, "dup@inspur.com", "user", 1));

        ApiException ex = assertThrows(ApiException.class,
                () -> userService.create(createRequest("dup@inspur.com", "重复用户", "secret123", null)));

        assertEquals(400, ex.getStatus());
        assertEquals("用户名已存在", ex.getMessage());
        verify(userRepository, never()).insert(any(UserEntity.class));
    }

    @Test
    void createDefaultsRoleToUserAndForcesPasswordChange() {
        when(userRepository.findByUsername("new@inspur.com")).thenReturn(null);
        when(userRepository.insert(any(UserEntity.class))).thenAnswer(invocation -> {
            UserEntity entity = invocation.getArgument(0);
            entity.setId(42L);
            return 42L;
        });

        UserView view = userService.create(
                createRequest(" new@inspur.com ", "新用户", "secret123", null));

        assertEquals(42L, view.getId());
        assertEquals("new@inspur.com", view.getUsername());
        assertEquals("user", view.getRole());
        assertEquals(1, view.getStatus());
        assertTrue(view.isMustChangePassword(), "管理员创建的账号首次登录必须改密");
        assertNotNull(view.getCreatedAt(), "创建时间应按 yyyy-MM-dd HH:mm:ss 输出");

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).insert(captor.capture());
        UserEntity inserted = captor.getValue();
        assertEquals("user", inserted.getRoleCode());
        assertEquals(1, inserted.getStatus());
        assertTrue(inserted.isMustChangePassword());
        assertTrue(passwordEncoder.matches("secret123", inserted.getPasswordHash()),
                "密码必须以 BCrypt 形式落库");
    }

    @Test
    void updateDowngradingLastActiveAdminRejected() {
        UserContext.set(new CurrentUser(1L, "root@inspur.com", "admin", false));
        when(userRepository.findById(2L)).thenReturn(user(2L, "only@inspur.com", "admin", 1));
        when(userRepository.countActiveAdmins()).thenReturn(1L);

        UserUpdateRequest request = updateRequest("唯一管理员", "user", 1);
        ApiException ex = assertThrows(ApiException.class, () -> userService.update(2L, request));

        assertEquals(400, ex.getStatus());
        assertEquals("系统必须保留至少一个启用的管理员", ex.getMessage());
        verify(userRepository, never()).updateProfile(anyLong(), anyString(), anyString(), anyInt());
    }

    @Test
    void updateDisablingLastActiveAdminRejected() {
        UserContext.set(new CurrentUser(1L, "root@inspur.com", "admin", false));
        when(userRepository.findById(2L)).thenReturn(user(2L, "only@inspur.com", "admin", 1));
        when(userRepository.countActiveAdmins()).thenReturn(1L);

        UserUpdateRequest request = updateRequest("唯一管理员", "admin", 0);
        ApiException ex = assertThrows(ApiException.class, () -> userService.update(2L, request));

        assertEquals(400, ex.getStatus());
        assertEquals("系统必须保留至少一个启用的管理员", ex.getMessage());
    }

    @Test
    void updateDowngradingAdminAllowedWhenAnotherActiveAdminExists() {
        UserContext.set(new CurrentUser(1L, "root@inspur.com", "admin", false));
        when(userRepository.findById(2L)).thenReturn(user(2L, "second@inspur.com", "admin", 1));
        when(userRepository.countActiveAdmins()).thenReturn(2L);

        userService.update(2L, updateRequest("第二管理员", "user", 1));

        verify(userRepository).updateProfile(2L, "第二管理员", "user", 1);
    }

    @Test
    void updateOwnRoleOrStatusRejected() {
        UserContext.set(new CurrentUser(7L, "me@inspur.com", "admin", false));
        when(userRepository.findById(7L)).thenReturn(user(7L, "me@inspur.com", "admin", 1));

        UserUpdateRequest downgrade = updateRequest("我自己", "user", 1);
        ApiException roleEx = assertThrows(ApiException.class, () -> userService.update(7L, downgrade));
        assertEquals(400, roleEx.getStatus());
        assertEquals("不能修改自己的角色或状态", roleEx.getMessage());

        UserUpdateRequest disable = updateRequest("我自己", "admin", 0);
        ApiException statusEx = assertThrows(ApiException.class, () -> userService.update(7L, disable));
        assertEquals(400, statusEx.getStatus());
        assertEquals("不能修改自己的角色或状态", statusEx.getMessage());

        verify(userRepository, never()).updateProfile(anyLong(), anyString(), anyString(), anyInt());
    }

    @Test
    void updateOwnDisplayNameAllowed() {
        UserContext.set(new CurrentUser(7L, "me@inspur.com", "admin", false));
        when(userRepository.findById(7L)).thenReturn(user(7L, "me@inspur.com", "admin", 1));

        userService.update(7L, updateRequest("改名后的我", "admin", 1));

        verify(userRepository).updateProfile(7L, "改名后的我", "admin", 1);
    }

    @Test
    void updateMissingUserReturns404() {
        UserContext.set(new CurrentUser(1L, "root@inspur.com", "admin", false));
        when(userRepository.findById(99L)).thenReturn(null);

        ApiException ex = assertThrows(ApiException.class,
                () -> userService.update(99L, updateRequest("幽灵", "user", 1)));

        assertEquals(404, ex.getStatus());
        assertEquals("用户不存在", ex.getMessage());
    }

    @Test
    void deleteSelfRejected() {
        UserContext.set(new CurrentUser(7L, "me@inspur.com", "admin", false));
        when(userRepository.findById(7L)).thenReturn(user(7L, "me@inspur.com", "admin", 1));

        ApiException ex = assertThrows(ApiException.class, () -> userService.delete(7L));

        assertEquals(400, ex.getStatus());
        assertEquals("不能删除当前登录账号", ex.getMessage());
        verify(userRepository, never()).deleteById(anyLong());
    }

    @Test
    void deleteLastActiveAdminRejected() {
        UserContext.set(new CurrentUser(1L, "root@inspur.com", "admin", false));
        when(userRepository.findById(2L)).thenReturn(user(2L, "only@inspur.com", "admin", 1));
        when(userRepository.countActiveAdmins()).thenReturn(1L);

        ApiException ex = assertThrows(ApiException.class, () -> userService.delete(2L));

        assertEquals(400, ex.getStatus());
        assertEquals("系统必须保留至少一个启用的管理员", ex.getMessage());
        verify(userRepository, never()).deleteById(anyLong());
    }

    @Test
    void deleteAdminAllowedWhenAnotherActiveAdminExists() {
        UserContext.set(new CurrentUser(1L, "root@inspur.com", "admin", false));
        when(userRepository.findById(2L)).thenReturn(user(2L, "second@inspur.com", "admin", 1));
        when(userRepository.countActiveAdmins()).thenReturn(2L);

        userService.delete(2L);

        verify(userRepository).deleteById(2L);
    }

    @Test
    void deleteMissingUserReturns404() {
        UserContext.set(new CurrentUser(1L, "root@inspur.com", "admin", false));
        when(userRepository.findById(88L)).thenReturn(null);

        ApiException ex = assertThrows(ApiException.class, () -> userService.delete(88L));

        assertEquals(404, ex.getStatus());
        assertEquals("用户不存在", ex.getMessage());
    }

    @Test
    void resetPasswordStoresHashAndForcesChange() {
        when(userRepository.findById(9L)).thenReturn(user(9L, "reset@inspur.com", "user", 1));

        userService.resetPassword(9L, "new-secret-123");

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).updatePassword(eq(9L), hashCaptor.capture(), eq(true));
        assertTrue(passwordEncoder.matches("new-secret-123", hashCaptor.getValue()),
                "重置密码必须写入新密码的 BCrypt hash");
    }

    @Test
    void resetPasswordMissingUserReturns404() {
        when(userRepository.findById(77L)).thenReturn(null);

        ApiException ex = assertThrows(ApiException.class,
                () -> userService.resetPassword(77L, "new-secret-123"));

        assertEquals(404, ex.getStatus());
        assertEquals("用户不存在", ex.getMessage());
    }

    private static UserEntity user(long id, String username, String role, int status) {
        UserEntity entity = new UserEntity();
        entity.setId(id);
        entity.setUsername(username);
        entity.setDisplayName(username);
        entity.setPasswordHash("$2a$10$placeholder");
        entity.setRoleCode(role);
        entity.setStatus(status);
        entity.setMustChangePassword(false);
        return entity;
    }

    private static UserCreateRequest createRequest(String username, String displayName,
                                                   String password, String role) {
        UserCreateRequest request = new UserCreateRequest();
        request.setUsername(username);
        request.setDisplayName(displayName);
        request.setPassword(password);
        request.setRole(role);
        return request;
    }

    private static UserUpdateRequest updateRequest(String displayName, String role, Integer status) {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setDisplayName(displayName);
        request.setRole(role);
        request.setStatus(status);
        return request;
    }
}
