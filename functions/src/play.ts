// Google Play Developer API: purchases.subscriptionsv2.get і subscriptions.acknowledge.
// Службовий акаунт функції потребує доступу в Play Console (дія Власника перед розгортанням).
import { logger } from "firebase-functions";
import { GoogleAuth } from "google-auth-library";
import { PACKAGE_NAME, PRODUCT_ID, type PlayApi, type PlaySubscription } from "./purchases.js";

const BASE = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE_NAME}/purchases`;

export function googlePlayApi(): PlayApi {
  const auth = new GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] });
  // Помилки бібліотеки містять адресу з токеном, тому назовні віддаємо лише код.
  const call = async <T>(method: "GET" | "POST", url: string): Promise<T | null> => {
    try {
      const client = await auth.getClient();
      return (await client.request<T>({ method, url, ...(method === "POST" ? { data: {} } : {}) })).data;
    } catch (error) {
      const status = (error as { response?: { status?: number } }).response?.status;
      if (method === "GET" && (status === 400 || status === 404 || status === 410)) {
        // Без токена: щоб помилка налаштування не виглядала мовчки як «покупки немає».
        logger.warn("play purchase not found", { status });
        return null;
      }
      throw new Error(`play api ${method} failed: ${status ?? "network"}`);
    }
  };
  return {
    getSubscription: (token) =>
      call<PlaySubscription>("GET", `${BASE}/subscriptionsv2/tokens/${encodeURIComponent(token)}`),
    acknowledge: async (token) => {
      await call("POST", `${BASE}/subscriptions/${PRODUCT_ID}/tokens/${encodeURIComponent(token)}:acknowledge`);
    },
  };
}
