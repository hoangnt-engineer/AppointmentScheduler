package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.DealershipRepository;
import com.appointmentscheduler.scheduling.domain.ShopHours;
import java.sql.ResultSet;
import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

/** Loads dealership timezone and weekly opening hours for scheduling policy checks (FR-024). */
@Service
public class DealershipSchedulingContextLoader {

    private static final RowMapper<ShopHours.DailyWindow> OPENING_HOURS_ROW_MAPPER =
            (ResultSet rs, int rowNum) ->
                    ShopHours.DailyWindow.fromPersistence(
                            rs.getShort("day_of_week"),
                            rs.getObject("opens_at", LocalTime.class),
                            rs.getObject("closes_at", LocalTime.class));

    private final DealershipRepository dealershipRepository;
    private final JdbcTemplate jdbcTemplate;

    public DealershipSchedulingContextLoader(
            DealershipRepository dealershipRepository, JdbcTemplate jdbcTemplate) {
        this.dealershipRepository = dealershipRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public DealershipSchedulingContext load(UUID dealershipId) {
        String timezone =
                dealershipRepository
                        .findById(dealershipId)
                        .orElseThrow(() -> SchedulingProblemException.validationError("Unknown dealershipId"))
                        .getTimezone();
        ZoneId zoneId;
        try {
            zoneId = ZoneId.of(timezone);
        } catch (DateTimeException invalidTimezone) {
            throw SchedulingProblemException.validationError("Unknown or invalid dealership timezone");
        }
        List<ShopHours.DailyWindow> windows =
                jdbcTemplate.query(
                        """
                        SELECT day_of_week, opens_at, closes_at
                        FROM dealership_opening_hours
                        WHERE dealership_id = ?
                        ORDER BY day_of_week
                        """,
                        OPENING_HOURS_ROW_MAPPER,
                        dealershipId);
        ShopHours shopHours = windows.isEmpty() ? ShopHours.empty() : ShopHours.of(windows);
        return new DealershipSchedulingContext(zoneId, shopHours);
    }

    public record DealershipSchedulingContext(ZoneId zoneId, ShopHours shopHours) {}
}