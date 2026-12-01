package uk.gov.hmcts.reform.pcs.judicial;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.Appointment;
import uk.gov.hmcts.reform.pcs.reference.service.JudicialProfileService;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Service
@Slf4j
public class JudicialCourtService {

    private final Cache<Integer, Optional<CourtVenue>> courts = Caffeine.newBuilder()
        .maximumSize(5_000)
        .expireAfterWrite(Duration.ofMinutes(15))
        .build();

    private final JudicialProfileService judicialProfiles;
    private final LocationReferenceService locationReferenceService;
    private final Clock ukClock;

    public JudicialCourtService(JudicialProfileService judicialProfiles,
                                LocationReferenceService locationReferenceService,
                                @Qualifier("ukClock") Clock ukClock) {
        this.judicialProfiles = judicialProfiles;
        this.locationReferenceService = locationReferenceService;
        this.ukClock = ukClock;
    }

    public Optional<CourtVenue> principalCourt(String judgeId) {
        LocalDate today = LocalDate.now(ukClock);
        Optional<Integer> epimmsId = judicialProfiles.findByIdamId(judgeId)
            .flatMap(profile -> Stream.ofNullable(profile.appointments()).flatMap(List::stream)
                .filter(appointment -> isCurrentPrincipal(appointment, today))
                .sorted(Comparator.comparing(Appointment::startDate, Comparator.nullsFirst(Comparator.naturalOrder()))
                    .reversed())
                .flatMap(appointment -> epimmsId(appointment.epimmsId()).stream())
                .findFirst());
        if (epimmsId.isEmpty()) {
            return Optional.empty();
        }
        try {
            return courts.get(epimmsId.get(),
                id -> locationReferenceService.getCourtVenues(List.of(id)).stream().findFirst());
        } catch (FeignException e) {
            log.warn("Could not resolve the judge's principal court (HTTP {})", e.status());
        } catch (RuntimeException e) {
            log.warn("Could not resolve the judge's principal court ({})", e.getClass().getSimpleName());
        }
        return Optional.empty();
    }

    private static boolean isCurrentPrincipal(Appointment appointment, LocalDate today) {
        return Boolean.parseBoolean(appointment.isPrincipalAppointment())
            && (appointment.startDate() == null || !appointment.startDate().isAfter(today))
            && (appointment.endDate() == null || !appointment.endDate().isBefore(today));
    }

    private static Optional<Integer> epimmsId(String value) {
        try {
            int id = Integer.parseInt(value);
            return id > 0 ? Optional.of(id) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
