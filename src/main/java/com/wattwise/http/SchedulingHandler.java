package com.wattwise.http;

import com.wattwise.model.ScheduleResult;
import com.wattwise.model.SchedulingRequest;
import com.wattwise.service.SchedulingService;
import com.wattwise.util.JsonCodec;

/**
 * Handles {@code POST /api/schedule} requests for intelligent priority-based
 * appliance scheduling and conflict validation.
 */
public class SchedulingHandler extends AbstractJsonPostHandler {

    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final SchedulingService schedulingService;

    public SchedulingHandler(SchedulingService schedulingService) {
        super(MAX_BODY_BYTES);
        this.schedulingService = schedulingService;
    }

    @Override
    protected String handlePost(String requestBody) {
        SchedulingRequest request = JsonCodec.parseSchedulingRequest(requestBody);
        ScheduleResult result = schedulingService.generateSchedule(request);
        return JsonCodec.toJson(result);
    }
}
