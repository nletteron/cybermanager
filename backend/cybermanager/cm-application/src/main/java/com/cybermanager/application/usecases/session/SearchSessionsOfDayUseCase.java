package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.session.SessionViewService;
import com.cybermanager.application.views.session.SessionView;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.queries.session.SearchSessionsOfDayQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class SearchSessionsOfDayUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(SearchSessionsOfDayUseCase.class);

    private final CafeSessionRepository sessionRepository;
    private final SessionViewService sessionViews;

    public SearchSessionsOfDayUseCase(CafeSessionRepository sessionRepository, SessionViewService sessionViews) {
        this.sessionRepository = sessionRepository;
        this.sessionViews = sessionViews;
    }

    @Transactional(readOnly = true)
    public List<SessionView> execute(SearchSessionsOfDayQuery query) {
        LocalDate date = query.date() == null ? LocalDate.now() : query.date();
        var sessions = sessionRepository.findByDay(date).stream()
                .map(sessionViews::toView)
                .toList();
        LOGGER.debug("Sessions of day loaded date={} count={}", date, sessions.size());
        return sessions;
    }

}
