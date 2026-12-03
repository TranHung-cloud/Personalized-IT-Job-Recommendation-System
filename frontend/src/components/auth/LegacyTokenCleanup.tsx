"use client";

import { useEffect } from "react";

export function LegacyTokenCleanup() {
  useEffect(() => {
    window.localStorage.removeItem("accessToken");
  }, []);

  return null;
}
