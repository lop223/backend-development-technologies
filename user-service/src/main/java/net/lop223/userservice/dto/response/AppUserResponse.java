package net.lop223.userservice.dto.response;

import net.lop223.userservice.entity.AppUser;
import net.lop223.userservice.utils.enums.Role;

import java.time.LocalDateTime;

public record AppUserResponse(
        Long id,
        String username,
        String email,
        String fullName,
        Role role,
        LocalDateTime createdAt,
        String createdBy,
        LocalDateTime updatedAt,
        String updatedBy
) {
    public AppUserResponse(
            Long id,
            String username,
            String email,
            String fullName,
            Role role,
            LocalDateTime createdAt
    ) {
        this(id, username, email, fullName, role, createdAt, null, null, null);
    }

    public static AppUserResponse from(AppUser user) {
        return new AppUserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getCreatedAt(),
                user.getCreatedBy(),
                user.getUpdatedAt(),
                user.getUpdatedBy()
        );
    }
}