package com.localagent.application.port.in;

import com.localagent.application.dto.RemovedBackground;

public interface RemoveBackgroundUseCase {
    RemovedBackground remove(byte[] image);
}
