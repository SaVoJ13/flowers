// Callable-функція liaGenerate (TASK-062). Розгортається лише з окремого дозволу Власника.
import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { defineSecret } from "firebase-functions/params";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { geminiGenerate } from "./gemini.js";
import { handleLiaRequest, LiaError } from "./handler.js";

initializeApp();
const geminiKey = defineSecret("GEMINI_API_KEY");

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
          generate: geminiGenerate(geminiKey.value()),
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
