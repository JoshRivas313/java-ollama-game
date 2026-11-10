package com.localagent.application.usecase;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.CreatedImage;
import com.localagent.application.dto.ImageJob;
import com.localagent.application.dto.ImageStyle;
import com.localagent.application.exception.ModelBusyException;
import com.localagent.application.port.in.CreateImageUseCase;
import com.localagent.application.port.in.ImageJobUseCase;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * Trabajos de dibujo en memoria. El dibujo lo sigue haciendo {@link CreateImageUseCase} (con su turno del modelo y su
 * sanitizador): esto solo lo ejecuta aparte y guarda el resultado hasta que alguien lo pida. Se acota a {@code maxJobs}
 * trabajos para no crecer sin límite; al llegar al tope se descarta el terminado más antiguo.
 */
public class ImageJobService implements ImageJobUseCase {

    private static final class Job {
        final String id = UUID.randomUUID().toString();
        final long startNanos = System.nanoTime();
        volatile long endNanos;                     // 0 mientras corre
        volatile ImageJob.Status status = ImageJob.Status.RUNNING;
        volatile CreatedImage image;
        volatile Exception error;

        ImageJob snapshot() {
            long end = endNanos == 0 ? System.nanoTime() : endNanos;
            return new ImageJob(id, status, (end - startNanos) / 1_000_000, image, error);
        }
    }

    private final CreateImageUseCase create;
    private final Executor executor;
    private final int maxJobs;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();

    public ImageJobService(CreateImageUseCase create, Executor executor, int maxJobs) {
        if (maxJobs < 1) {
            throw new IllegalArgumentException("maxJobs debe ser >= 1");
        }
        this.create = create;
        this.executor = executor;
        this.maxJobs = maxJobs;
    }

    @Override
    public String start(String description, AgentOptions options) {
        return start(description, options, ImageStyle.ILLUSTRATION);
    }

    @Override
    public synchronized String start(String description, AgentOptions options, ImageStyle style) {
        evictFinishedIfFull();
        if (jobs.size() >= maxJobs) throw new ModelBusyException();
        Job job = new Job();
        jobs.put(job.id, job);
        try {
            executor.execute(() -> run(job, description, options, style));
        } catch (RuntimeException e) {
            jobs.remove(job.id);
            throw e;
        }
        return job.id;
    }

    private void run(Job job, String description, AgentOptions options, ImageStyle style) {
        try {
            CreatedImage made = create.create(description, options, style);
            finish(job, ImageJob.Status.DONE, made, null);
        } catch (Exception e) {
            finish(job, ImageJob.Status.FAILED, null, e);
        }
    }

    /** Un trabajo cancelado conserva su estado: lo que el modelo termine después se descarta. */
    private static synchronized void finish(Job job, ImageJob.Status status, CreatedImage image, Exception error) {
        if (job.status != ImageJob.Status.RUNNING) {
            return;
        }
        job.image = image;
        job.error = error;
        job.endNanos = System.nanoTime();
        job.status = status;
    }

    @Override
    public Optional<ImageJob> find(String id) {
        return Optional.ofNullable(jobs.get(id)).map(Job::snapshot);
    }

    @Override
    public boolean cancel(String id) {
        Job job = jobs.get(id);
        if (job == null || job.status != ImageJob.Status.RUNNING) {
            return false;
        }
        finish(job, ImageJob.Status.CANCELLED, null, null);
        return job.status == ImageJob.Status.CANCELLED;
    }

    private void evictFinishedIfFull() {
        if (jobs.size() < maxJobs) {
            return;
        }
        jobs.values().stream()
                .filter(j -> j.status != ImageJob.Status.RUNNING)
                .min(Comparator.comparingLong(j -> j.endNanos))
                .ifPresent(oldest -> jobs.remove(oldest.id));
    }
}
