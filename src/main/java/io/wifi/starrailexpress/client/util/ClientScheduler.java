package io.wifi.starrailexpress.client.util;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.concurrent.CopyOnWriteArrayList;

public class ClientScheduler {
   private static final CopyOnWriteArrayList<ScheduledTask> TASKS = new CopyOnWriteArrayList<ScheduledTask>();

   public static ScheduledTask schedule(Runnable action, int delayTicks) {
      ScheduledTask task = new ScheduledTask(delayTicks, action);
      TASKS.add(task);
      return task;
   }

   public static class ScheduledTask {
      private int ticksLeft;
      private final Runnable action;
      private volatile boolean cancelled = false;

      public ScheduledTask(int delayTicks, Runnable action) {
         this.ticksLeft = delayTicks;
         this.action = action;
      }

      public boolean tick() {
         if (this.cancelled) {
            return true;
         } else if (--this.ticksLeft <= 0) {
            this.action.run();
            return true;
         } else {
            return false;
         }
      }

      public void cancel() {
         this.cancelled = true;
      }
   }

   public static void init() {
      ClientTickEvents.END_WORLD_TICK.register(world -> tickTasks());
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT
            .register((handler, client) -> TASKS.clear());
   }

   static void tickTasks() {
      // 快照遍历，先摘除到期任务。回调可安全安排下个 tick 的任务。
      for (ScheduledTask task : TASKS) {
         if (task.cancelled || task.ticksLeft <= 1) {
            if (TASKS.remove(task)) task.tick();
         } else {
            task.ticksLeft--;
         }
      }
   }
}
