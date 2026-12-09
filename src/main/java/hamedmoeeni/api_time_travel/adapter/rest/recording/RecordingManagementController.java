package hamedmoeeni.api_time_travel.adapter.rest.recording;

import hamedmoeeni.api_time_travel.domain.routing.Route;
import hamedmoeeni.api_time_travel.usecase.Page;
import hamedmoeeni.api_time_travel.usecase.recording.RecordingManager;
import hamedmoeeni.api_time_travel.usecase.recording.RecordingSearchService;
import hamedmoeeni.api_time_travel.usecase.routing.RoutingManager;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("${att.management.uri-path}/recording")
class RecordingManagementController {
    private final RecordingManager recordingManager;
    private final RecordingSearchService recordingSearchService;
    private final CriteriaDtoMapper criteriaDtoMapper;
    private final RecordingDtoMapper recordingDtoMapper;
    private final RoutingManager routingManager;

    public RecordingManagementController(RecordingManager recordingManager, RecordingSearchService recordingSearchService, CriteriaDtoMapper criteriaDtoMapper, RecordingDtoMapper recordingDtoMapper, RoutingManager routingManager) {
        this.recordingManager = recordingManager;
        this.recordingSearchService = recordingSearchService;
        this.criteriaDtoMapper = criteriaDtoMapper;
        this.recordingDtoMapper = recordingDtoMapper;
        this.routingManager = routingManager;
    }

    @PostMapping("/enable")
    public Mono<Void> enableStats() {
        return recordingManager.enableRecording(true).then(Mono.empty());
    }

    @PostMapping("/disable")
    public Mono<Void> disableStats() {
        return recordingManager.enableRecording(false).then(Mono.empty());
    }

    @GetMapping
    public Mono<Page<RecordingDto>> search(CriteriaDto criteriaDto) {
        return recordingSearchService.search(criteriaDtoMapper.fromCriteriaDto(criteriaDto))
                .zipWith(routingManager.getRoutes().collectList())
                .map(tuple -> {
                    Map<String, String> idNameMap = tuple.getT2().stream().collect(Collectors.toMap(Route::getId, Route::getName));
                    Page<RecordingDto> ret = tuple.getT1().map(recordingDtoMapper::toRecordingDto);
                    ret.getContent().forEach(recordingDto -> recordingDto.setRouteName(idNameMap.get(recordingDto.getRouteId())));
                    return ret;
                });
    }
}
