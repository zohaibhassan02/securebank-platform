import Fastify, { type FastifyInstance } from 'fastify';

/**
 * Health server. {@code /health} reports liveness plus whether the Kafka consumer is currently
 * joined to its group (readiness signal for the message pipeline).
 */
export function buildServer(isKafkaConnected: () => boolean): FastifyInstance {
  const app = Fastify({ logger: false });

  app.get('/health', async (_request, reply) => {
    return reply.code(200).send({
      status: 'ok',
      kafka: isKafkaConnected() ? 'connected' : 'disconnected',
    });
  });

  return app;
}
