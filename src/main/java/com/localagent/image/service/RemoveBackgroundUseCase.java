package com.localagent.image.service;

import com.localagent.image.service.RemovedBackground;

public interface RemoveBackgroundUseCase {
    RemovedBackground remove(byte[] image);
}
