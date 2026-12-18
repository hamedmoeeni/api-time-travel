package hamedmoeeni.api_time_travel.adapter.rest.recording;

import lombok.Data;

import java.util.Map;

@Data
class RecordingDto {
    private String requestId;
    private String routeId;
    private String routeName;
    private Long timestamp;
    private String url;
    private String method;
    private Map<String,String> requestHeaders;
    private String requestBody;
    private Long duration;
    private String responseStatus;
    private Map<String,String> responseHeaders;
    private String responseBody;
}
