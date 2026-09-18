package com.ventourkids.management.tourguide.service;

import com.ventourkids.management.tourguide.dto.QuickAddTourGuideRequest;
import com.ventourkids.management.tourguide.dto.RegisterTourGuideRequest;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.dto.UnregisteredAccountResponse;
import com.ventourkids.management.tourguide.dto.UpdateTourGuideRequest;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;

import java.util.List;
import java.util.UUID;

public interface TourGuideService {
    TourGuideResponse register(RegisterTourGuideRequest req, UUID actorAccountId);

    /**
     * Tạo Account + role TOUR_GUIDE + profile trong 1 bước, chỉ cần tên+SĐT — cho HDV không thuộc
     * biên chế công ty mà operator cần thêm nhanh, không qua luồng tạo nhân sự (Admin-only, cần
     * mật khẩu). Account tạo ra không có password_hash — chưa đăng nhập được (2026-07-24).
     */
    TourGuideResponse quickAdd(QuickAddTourGuideRequest req, UUID actorAccountId);

    TourGuideResponse update(UUID id, UpdateTourGuideRequest req, UUID actorAccountId);

    TourGuideResponse findById(UUID id);

    List<TourGuideResponse> findAll(TourGuideStatus statusFilter, String keyword);

    List<UnregisteredAccountResponse> findUnregisteredAccounts();

    TourGuideResponse activate(UUID id, UUID actorAccountId);

    TourGuideResponse deactivate(UUID id, UUID actorAccountId);
}
