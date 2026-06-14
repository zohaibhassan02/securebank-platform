import { loadConfig } from './config';
import { createLogger } from './logging';
import { NotificationConsumer } from './consumers';
import { buildServer } from './server';

async function main(): Promise<void> {
  const config = loadConfig();
  const logger = createLogger(config.logLevel);
  const consumer = new NotificationConsumer(config, logger);
  const server = buildServer(() => consumer.isConnected());

  let shuttingDown = false;
  const shutdown = async (signal: string): Promise<void> => {
    if (shuttingDown) {
      return;
    }
    shuttingDown = true;
    logger.info({ signal }, 'Shutting down — committing offsets and closing connections');
    try {
      await consumer.stop();
      await server.close();
      logger.info('Shutdown complete');
      process.exit(0);
    } catch (error) {
      logger.error({ err: error }, 'Error during shutdown');
      process.exit(1);
    }
  };

  process.on('SIGTERM', () => {
    void shutdown('SIGTERM');
  });
  process.on('SIGINT', () => {
    void shutdown('SIGINT');
  });

  await consumer.start();
  await server.listen({ port: config.healthPort, host: '0.0.0.0' });
  logger.info(
    { healthPort: config.healthPort, brokers: config.brokers, groupId: config.groupId },
    'notification-service started',
  );
}

main().catch((error) => {
  // Logger may not exist yet if config failed to load; fall back to stderr.
  // eslint-disable-next-line no-console
  console.error('Fatal startup error', error);
  process.exit(1);
});
