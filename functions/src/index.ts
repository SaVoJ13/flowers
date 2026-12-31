// Callable-функція liaGenerate (TASK-062). Розгортається лише з окремого дозволу Власника.
import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { defineSecret } from "firebase-functions/params";
import { onMessagePublished } from "firebase-functions/v2/pubsub";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { claudeGenerate } from "./claude.js";
import { geminiGenerate } from "./gemini.js";
import { handleLiaRequest, LiaError } from "./handler.js";
import { isClaude } from "./model.js";
import { googlePlayApi } from "./play.js";
import { handleNotification, verifyPurchase } from "./purchases.js";
import { QuotaStore } from "./quota.js";

initializeApp();
const geminiKey = defineSecret("GEMINI_API_KEY");
// Один клієнт на екземпляр: щоб не отримувати перепустку Google на кожен запит.
let claude: ReturnType<typeof claudeGenerate> | undefined;

export const liaGenerate = onCall(
  {
    region: "europe-west1",
    enforceAppCheck: true,
    consumeAppCheckToken: true,
    secrets: [geminiKey],
    timeoutSeconds: 120,
    memory: "512MiB",
    // Типові 80 запитів із фото на один екземпляр не вміщаються в пам'ять.
    concurrency: 8,
    maxInstances: 5,
  },
  async (request) => {
    try {
      return await handleLiaRequest(
        {
          db: getFirestore(),
          generate: (modelRequest, signal) => (isClaude(modelRequest.model)
            ? (claude ??= claudeGenerate(process.env.GCLOUD_PROJECT!))
            : geminiGenerate(geminiKey.value()))(modelRequest, signal),
          log: (reason) => logger.warn("lia request failed", { reason }),
        },
        {
          uid: request.auth?.uid,
          attested: request.app !== undefined,
          tokenAlreadyConsumed: request.app?.alreadyConsumed === true,
        },
        request.data,
      );
    } catch (error) {
      if (error instanceof LiaError) {
        throw new HttpsError(error.code, error.reason, { reason: error.reason, resetsAt: error.resetsAt });
      }
      logger.error("lia unexpected failure", { name: (error as Error).name });
      throw new HttpsError("internal", "INTERNAL");
    }
  },
);

const purchases = () => ({ play: googlePlayApi(), store: new QuotaStore(getFirestore()) });

export const liaVerifyPurchase = onCall(
  { region: "europe-west1", enforceAppCheck: true, consumeAppCheckToken: true, maxInstances: 3 },
  async (request) => {
    if (!request.auth?.uid) throw new HttpsError("unauthenticated", "NO_USER");
    if (request.app?.alreadyConsumed) throw new HttpsError("failed-precondition", "APP_CHECK");
    const token = (request.data as { purchaseToken?: unknown } | null)?.purchaseToken;
    if (typeof token !== "string" || !token || token.length > 4096) {
      throw new HttpsError("invalid-argument", "BAD_REQUEST");
    }
    try {
      return { status: await verifyPurchase(purchases(), request.auth.uid, token) };
    } catch (error) {
      logger.warn("purchase check failed", { name: (error as Error).name });
      throw new HttpsError("unavailable", "PURCHASE_CHECK");
    }
  },
);

/** Тема Pub/Sub, яку задають у Play Console (Real-time developer notifications). */
export const liaPlayNotifications = onMessagePublished(
  { topic: "play-billing", region: "europe-west1", retry: true, maxInstances: 3 },
  async (event) => {
    let data: unknown;
    try {
      data = event.data.message.json;
    } catch {
      return; // Зіпсоване повідомлення повторювати нема сенсу.
    }
    await handleNotification(purchases(), data);
  },
);
