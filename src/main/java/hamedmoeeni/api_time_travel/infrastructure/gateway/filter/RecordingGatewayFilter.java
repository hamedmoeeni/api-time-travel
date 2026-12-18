package hamedmoeeni.api_time_travel.infrastructure.gateway.filter;

import hamedmoeeni.api_time_travel.adapter.collector.recording.port.RecordingDataCollectorInfrastructure;
import hamedmoeeni.api_time_travel.domain.recording.Recording;
import org.reactivestreams.Publisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Map;

@Component
class RecordingGatewayFilter implements GlobalFilter, Ordered, RecordingDataCollectorInfrastructure {
    private static final String ATTRIBUTE_REQUEST_RECORDING = "REQUEST_RECORDING";
    private final Logger logger = LoggerFactory.getLogger(RecordingGatewayFilter.class);
    private final ApplicationEventPublisher applicationEventPublisher;
    private final ApplicationContext applicationContext;

    private boolean storeBodies = false;
    private boolean bypassed = false;

    RecordingGatewayFilter(ApplicationEventPublisher applicationEventPublisher, ApplicationContext applicationContext) {
        this.applicationEventPublisher = applicationEventPublisher;
        this.applicationContext = applicationContext;
    }


    @Override
    public Mono<Boolean> enable(boolean enable) {
        return Mono.fromCallable(() -> {
            this.bypassed = !enable;
            return true;
        });
    }

    @Override
    public Mono<Boolean> enablePlayback(boolean enable) {
        return Mono.fromCallable(() -> {
            this.storeBodies = enable;
            return true;
        });
    }

    @Override
    public int getOrder() {
        //This filter needs to be before NettyWriteResponseFilter in chain
        return -2;
    }

    @SuppressWarnings("NullableProblems")
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (bypassed) {
            return chain.filter(exchange);
        } else {
            return chain.filter(exchange.mutate().request(logRequestBody(exchange)).response(logResponseBody(exchange)).build());
        }
    }

    private ServerHttpRequestDecorator logRequestBody(ServerWebExchange exchange) {
        return new ServerHttpRequestDecorator(exchange.getRequest()) {
            @SuppressWarnings("NullableProblems")
            @Override
            public Flux<DataBuffer> getBody() {
                /* When request body is empty, xchange.getRequest().getBody().buffer() won't be called,
                 * so we are forced to call store request details twice
                 */
                storeRequestDetails(exchange);
                if (storeBodies) {
                    return exchange.getRequest().getBody().buffer().map(dataBuffers -> {
                        DataBufferFactory dataBufferFactory = new DefaultDataBufferFactory();
                        DataBuffer join = dataBufferFactory.join(dataBuffers);
                        byte[] content = new byte[join.readableByteCount()];
                        join.read(content);
                        DataBufferUtils.release(join);

                        String bodyStr = new String(content, StandardCharsets.UTF_8);
                        storeRequestDetails(exchange, bodyStr);
                        return new DefaultDataBufferFactory().wrap(content);
                    });
                } else {
                    return super.getBody();
                }
            }
        };
    }


    private ServerHttpResponseDecorator logResponseBody(final ServerWebExchange exchange) {
        return new ServerHttpResponseDecorator(exchange.getResponse()) {

            @SuppressWarnings("NullableProblems")
            @Override
            public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
                if (storeBodies) {
                    Flux<? extends DataBuffer> flux = (Flux<? extends DataBuffer>) body;
                    return super.writeWith(flux.buffer().map(buffer -> {

                        DataBufferFactory dataBufferFactory = new DefaultDataBufferFactory();
                        DataBuffer join = dataBufferFactory.join(buffer);
                        byte[] content = new byte[join.readableByteCount()];
                        join.read(content);
                        DataBufferUtils.release(join);

                        String bodyStr = new String(content, StandardCharsets.UTF_8);
                        storeResponseDetails(exchange, exchange.getResponse(), bodyStr);

                        getDelegate().getHeaders().setContentLength(bodyStr.getBytes().length);
                        return bufferFactory().wrap(bodyStr.getBytes());
                    }));
                } else {
                    storeResponseDetails(exchange, exchange.getResponse());
                    return super.writeWith(body);
                }
            }
        };
    }

    private void storeRequestDetails(ServerWebExchange exchange) {
        storeRequestDetails(exchange, null);
    }

    private void storeRequestDetails(ServerWebExchange exchange, String bodyStr) {
        //When recording object already exists, it means this method is called twice, so just save body
        if (exchange.getAttribute(ATTRIBUTE_REQUEST_RECORDING) != null && exchange.getAttribute(ATTRIBUTE_REQUEST_RECORDING) instanceof Recording) {
            //noinspection DataFlowIssue
            ((Recording) exchange.getAttribute(ATTRIBUTE_REQUEST_RECORDING)).setRequestBody(bodyStr);
        }
        //Store timestamp on exchange, it will be used to calculate duration when response is ready
        ZonedDateTime now = ZonedDateTime.now();
        //Ids
        String requestId = exchange.getAttribute(ServerWebExchange.LOG_ID_ATTRIBUTE);
        String routeId = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_PREDICATE_MATCHED_PATH_ROUTE_ID_ATTR);
        if (routeId == null) {
            Object route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
            if (route instanceof Route) {
                routeId = ((Route) route).getId();
            }
        }
        //Request details
        ServerHttpRequest request = exchange.getRequest();
        String url = request.getURI().toString();
        String method = request.getMethod().toString();
        Map<String, String> headers = request.getHeaders().toSingleValueMap();
        //
        Recording recording = new Recording()
                .setType(Recording.Type.REQUEST)
                .setRequestId(requestId)
                .setRouteId(routeId)
                .setTimestamp(now)
                .setUrl(url)
                .setMethod(method)
                .setRequestHeaders(headers)
                .setRequestBody(bodyStr);
        exchange.getAttributes().put(ATTRIBUTE_REQUEST_RECORDING, recording);
        //Event
        this.applicationEventPublisher.publishEvent(recording);
    }

    private void storeResponseDetails(ServerWebExchange exchange, ServerHttpResponse response) {
        storeResponseDetails(exchange, response, null);
    }

    private void storeResponseDetails(ServerWebExchange exchange, ServerHttpResponse response, String bodyStr) {
        //Response details
        int status = response.getStatusCode() == null ? 0 : response.getStatusCode().value();
        Map<String, String> headers = response.getHeaders().toSingleValueMap();
        //Duration
        Object requestRecordingObject = exchange.getAttribute(ATTRIBUTE_REQUEST_RECORDING);
        if (requestRecordingObject instanceof Recording requestRecording) {
            //Event
            try {
                this.applicationEventPublisher.publishEvent(
                        requestRecording.clone()
                                .setType(Recording.Type.RESPONSE)
                                .setDuration(Duration.between(requestRecording.getTimestamp(), ZonedDateTime.now()).toMillis())
                                .setResponseStatus(status)
                                .setResponseHeaders(headers)
                                .setResponseBody(bodyStr)
                );
            } catch (CloneNotSupportedException e) {
                logger.error("Shutting down because could not clone request recording", e);
                ((ConfigurableApplicationContext) applicationContext).close();
            }
        } else {
            logger.error("Shutting down because exchange doesn't contain request recording");
            ((ConfigurableApplicationContext) applicationContext).close();
        }
    }

}
