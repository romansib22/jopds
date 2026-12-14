package ru.rs.jopds.importing;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScanStatusServiceTest {

    /** Из потоков, стартующих одновременно, флаг сканирования достаётся ровно одному */
    @Test
    void concurrentStartsLetExactlyOneThrough() throws Exception {
        ScanStatusService service = new ScanStatusService();
        int threads = 16;
        CountDownLatch gun = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Boolean>> starts = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                starts.add(pool.submit(() -> {
                    gun.await();
                    return service.tryStartScan();
                }));
            }
            gun.countDown();

            int accepted = 0;
            for (Future<Boolean> start : starts) {
                if (start.get(10, TimeUnit.SECONDS)) {
                    accepted++;
                }
            }
            assertEquals(1, accepted);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Статус — единый объект: результат прошлого импорта не виден, пока идёт следующий */
    @Test
    void statusReflectsLastOutcome() {
        ScanStatusService service = new ScanStatusService();
        assertEquals(new ScanStatus(false, null, null), service.getStatus());

        assertTrue(service.tryStartScan());
        assertEquals(new ScanStatus(true, null, null), service.getStatus());

        service.completeError("Ошибка при импорте: сбой");
        assertEquals(new ScanStatus(false, null, "Ошибка при импорте: сбой"), service.getStatus());

        // После сбоя флаг свободен, сообщение об ошибке уступает место новому запуску
        assertTrue(service.tryStartScan());
        assertEquals(new ScanStatus(true, null, null), service.getStatus());

        service.completeSuccess("Импортировано книг: 3");
        assertFalse(service.isScanning());
        assertEquals(new ScanStatus(false, "Импортировано книг: 3", null), service.getStatus());
    }
}
