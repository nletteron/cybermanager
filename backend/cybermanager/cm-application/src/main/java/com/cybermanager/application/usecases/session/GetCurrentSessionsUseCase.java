package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.session.SessionViewService;
import com.cybermanager.application.views.session.CurrentSessionsView;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GetCurrentSessionsUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(GetCurrentSessionsUseCase.class);

    private final CafeSessionRepository sessionRepository;
    private final SessionViewService sessionViews;

    public GetCurrentSessionsUseCase(CafeSessionRepository sessionRepository, SessionViewService sessionViews) {
        this.sessionRepository = sessionRepository;
        this.sessionViews = sessionViews;
    }

    @Transactional(readOnly = true)
    public CurrentSessionsView execute() {
        var sessions = sessionRepository.findAll().stream()
                .filter(session -> session.endedAt() == null || !session.paid())
                .map(sessionViews::toView)
                .toList();
        LOGGER.debug("Current sessions loaded count={}", sessions.size());
        return new CurrentSessionsView(sessions);
    }

}
