package concurrency;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/** One FIFO queue and one dedicated consumer per event in this backend. */
public final class EventThreadManager implements AutoCloseable {
    private static final class Worker {
        final EnrollmentRequestQueue queue = new EnrollmentRequestQueue();
        final EnrollmentProducer producer = new EnrollmentProducer(queue);
        final Thread thread;

        Worker(int id) {
            thread = new Thread(new EnrollmentConsumer(queue), "event-" + id);
            thread.start();
        }
    }

    private final Map<Integer, Worker> workers = new HashMap<>();
    private boolean closed;

    public synchronized void startEvent(int event) {
        if (closed) throw new IllegalStateException("Event workers closed");
        if (!workers.containsKey(event)) {
            Worker worker = new Worker(event);
            workers.put(event, worker);
        }
    }

    public String processEvent(int event, Callable<String> operation) throws SQLException {
        FutureTask<String> task = new FutureTask<>(operation);
        synchronized (this) {
            Worker worker = workers.get(event);
            if (closed || worker == null) throw new IllegalStateException("Event worker unavailable");
            worker.producer.produce(task);
        }
        boolean interrupted = false;
        try {
            // An accepted request may commit even if its caller is interrupted.
            while (true) {
                try { return task.get(); }
                catch (InterruptedException e) { interrupted = true; }
            }
        } catch (ExecutionException e) {
            if (e.getCause() instanceof SQLException sql) throw sql;
            if (e.getCause() instanceof RuntimeException failure) throw failure;
            throw new IllegalStateException("Registration worker failed", e.getCause());
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        synchronized (this) {
            closed = true;
            for (Worker worker : workers.values()) worker.queue.close();
        }
        boolean interrupted = false;
        for (Worker worker : workers.values()) {
            while (worker.thread.isAlive()) {
                try { worker.thread.join(); }
                catch (InterruptedException e) { interrupted = true; }
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }
}
