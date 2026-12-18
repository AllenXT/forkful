"use client";
import { Client, type IMessage } from "@stomp/stompjs";
import { useEffect, useEffectEvent } from "react";
import { getAccessToken, refreshSession } from "./api";
import type { OrderEvent } from "./types";

const WS_URL = process.env.NEXT_PUBLIC_WS_URL ?? "ws://localhost:8080/ws";

/**
 * Subscribes to a STOMP destination while mounted. The JWT goes in the
 * CONNECT frame (browsers cannot set headers on a WebSocket handshake).
 * stompjs reconnects automatically; each attempt picks up a fresh token.
 */
export function useOrderEvents(destination: string | null, onEvent: (e: OrderEvent) => void) {
  const handle = useEffectEvent(onEvent);
  useEffect(() => {
    if (!destination) return;
    const client = new Client({
      brokerURL: WS_URL,
      reconnectDelay: 3000,
      beforeConnect: async () => {
        if (!getAccessToken()) await refreshSession();
        client.connectHeaders = { Authorization: `Bearer ${getAccessToken() ?? ""}` };
      },
      onConnect: () => {
        client.subscribe(destination, (msg: IMessage) => handle(JSON.parse(msg.body) as OrderEvent));
      },
    });
    client.activate();
    return () => void client.deactivate();
  }, [destination]);
}
