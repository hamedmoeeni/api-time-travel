package hamedmoeeni.api_time_travel.infrastructure.persistence.recording;

import lombok.Data;

import java.util.Map;

@Data
class RecordingEntityRequestDetails {
    private String requestId;
    private String routeId;
    private Long timestamp;
    private String url;
    private String method;
    private Map<String,String> requestHeaders;
    private String requestBody;
}
