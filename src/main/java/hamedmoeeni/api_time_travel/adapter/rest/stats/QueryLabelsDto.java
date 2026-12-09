package hamedmoeeni.api_time_travel.adapter.rest.stats;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
class QueryLabelsDto {
    private List<String> methods;
    private List<String> status;
    private Map<String,String> routeIdNameMap;
    private List<String> urls;
}
