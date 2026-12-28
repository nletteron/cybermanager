package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.views.customer.GeneratedArchiveFileView;
import com.cybermanager.domain.ports.customer.GeneratedArchiveFileRepository;
import com.cybermanager.domain.queries.customer.ListGeneratedArchiveFilesQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ListGeneratedArchiveFilesUseCase {

    private final GeneratedArchiveFileRepository generatedArchiveFileRepository;

    public ListGeneratedArchiveFilesUseCase(
            GeneratedArchiveFileRepository generatedArchiveFileRepository
    ) {

        this.generatedArchiveFileRepository = generatedArchiveFileRepository;
    }

    @Transactional(readOnly = true)
    public List<GeneratedArchiveFileView> execute(ListGeneratedArchiveFilesQuery query) {
        return generatedArchiveFileRepository.findRecent().stream()
                .map(file -> new GeneratedArchiveFileView(file.id(), file.fileName(), file.fileType(), file.generatedBy(), file.generatedAt()))
                .toList();
    }

}
