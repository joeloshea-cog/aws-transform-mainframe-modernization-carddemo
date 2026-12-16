package com.carddemo.posting.posting;

import java.time.LocalDateTime;

/** Source of the processing timestamp, so tests can fix it. */
public interface Clock {

    LocalDateTime now();
}
