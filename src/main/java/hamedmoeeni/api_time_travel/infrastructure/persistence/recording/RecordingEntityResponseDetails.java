package hamedmoeeni.api_time_travel.infrastructure.persistence.recording;

import lombok.Data;

import java.util.Map;

@Data
class RecordingEntityResponseDetails {
    private String requestId;
    private Long duration;
    private Integer responseStatus;
    private Map<String,String> responseHeaders;
    private String responseBody;
}
