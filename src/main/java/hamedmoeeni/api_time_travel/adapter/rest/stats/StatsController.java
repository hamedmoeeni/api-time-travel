package hamedmoeeni.api_time_travel.adapter.rest.stats;

import hamedmoeeni.api_time_travel.domain.routing.Route;
import hamedmoeeni.api_time_travel.usecase.recording.RecordingStatsService;
import hamedmoeeni.api_time_travel.usecase.routing.RoutingManager;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("${att.management.uri-path}/stats")
class StatsController {
    private final RecordingStatsService recordingStatsService;
    private final RoutingManager routingManager;
    private final QueryLabelsDtoMapper queryLabelsDtoMapper;
    private final StatsQueryDtoMapper statsQueryDtoMapper;
    private final StatsTimeSeriesDtoMapper statsTimeSeriesDtoMapper;

    StatsController(RecordingStatsService recordingStatsService, RoutingManager routingManager, QueryLabelsDtoMapper queryLabelsDtoMapper, StatsQueryDtoMapper statsQueryDtoMapper, StatsTimeSeriesDtoMapper statsTimeSeriesDtoMapper) {
        this.recordingStatsService = recordingStatsService;
        this.routingManager = routingManager;
        this.queryLabelsDtoMapper = queryLabelsDtoMapper;
        this.statsQueryDtoMapper = statsQueryDtoMapper;
        this.statsTimeSeriesDtoMapper = statsTimeSeriesDtoMapper;
    }

    @GetMapping("/labels")
    public Mono<QueryLabelsDto> getLabels() {
        return recordingStatsService.getQueryLabels()
                .zipWith(routingManager.getRoutes().collect(Collectors.toMap(Route::getId, Route::getName)))
                .map(tuple -> {
                    QueryLabelsDto dto = queryLabelsDtoMapper.toDto(tuple.getT1());
                    dto.setRouteIdNameMap(tuple.getT1().getRouteIds().stream()
                            .collect(Collectors.toMap(o -> o, o -> tuple.getT2().getOrDefault(o, o)))
                    );
                    return dto;
                });
    }

    @GetMapping("/timeseries")
    public Mono<List<StatsTimeSeriesDto>> getStats(StatsQueryDto statsQueryDto) {
        return recordingStatsService.queryTimeSeries(statsQueryDtoMapper.fromDto(statsQueryDto))
                .zipWith(statsQueryDto.getGroupBy().equalsIgnoreCase("routeId") ? routingManager.getRoutes().collect(Collectors.toMap(Route::getId, Route::getName)) : Mono.just(Map.of("", "")))
                .map(tuple -> tuple.getT1().stream()
                        .map(s -> {
                            StatsTimeSeriesDto dto = statsTimeSeriesDtoMapper.toDto(s);
                            if (statsQueryDto.getGroupBy().equalsIgnoreCase("routeId")) {
                                String newLabel = tuple.getT2().get(dto.getLabel());
                                if (newLabel != null) {
                                    dto.setLabel(newLabel);
                                }
                            }
                            return dto;
                        }).toList()
                );
    }
}
