import {
  Heart,
  Laptop,
  Utensils,
  Phone,
  Moon,
  Sparkles,
} from "lucide-react";
import { moodIconKeyFor } from "../types";

export function TwoDotHeartMark({
  paired = true,
  width = 36,
}: {
  paired?: boolean;
  width?: number;
}) {
  const height = Math.round(width * 0.48);
  return (
    <svg
      width={width}
      height={height}
      viewBox="0 0 36 18"
      fill="none"
      aria-hidden="true"
    >
      <path
        d="M6.5 13.5 Q18 4 29.5 13.5"
        stroke="var(--hairline-strong)"
        strokeWidth="1.4"
        strokeLinecap="round"
        strokeDasharray={paired ? undefined : "2.5 2.5"}
      />
      <circle cx="5" cy="13.5" r="3" fill="var(--text-primary)" />
      {paired ? (
        <>
          <circle cx="31" cy="13.5" r="3" fill="var(--accent)" />
          <path
            d="M18 10.6l-.5-.45C15.8 8.6 14.7 7.6 14.7 6.35c0-1 .8-1.8 1.8-1.8.57 0 1.12.27 1.5.7.38-.43.93-.7 1.5-.7 1 0 1.8.8 1.8 1.8 0 1.25-1.1 2.25-2.8 3.8l-.5.45z"
            fill="var(--accent)"
          />
        </>
      ) : (
        <>
          <circle
            cx="31"
            cy="13.5"
            r="2.4"
            stroke="var(--accent)"
            strokeWidth="1.4"
          />
          <path
            d="M18 10.4l-.45-.4C16 8.6 15 7.7 15 6.5c0-.9.7-1.6 1.6-1.6.5 0 1 .24 1.4.62.4-.38.9-.62 1.4-.62.9 0 1.6.7 1.6 1.6 0 1.2-1 2.1-2.55 3.5l-.45.4z"
            stroke="var(--accent)"
            strokeWidth="1.1"
            strokeLinejoin="round"
          />
        </>
      )}
    </svg>
  );
}

export function CuteEmptyEnvelope() {
  return (
    <svg width="96" height="72" viewBox="0 0 96 72" fill="none" aria-hidden="true">
      <rect
        x="16"
        y="24"
        width="64"
        height="44"
        rx="8"
        fill="var(--surface)"
        stroke="var(--hairline-strong)"
        strokeWidth="1.5"
      />
      <path
        d="M20 28 L48 49 L76 28"
        stroke="var(--hairline-strong)"
        strokeWidth="1.5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <path
        d="M48 53.5l-.85-.77C44.2 50.05 42.3 48.35 42.3 46.2c0-1.72 1.35-3.05 3.05-3.05.98 0 1.92.46 2.65 1.18.73-.72 1.67-1.18 2.65-1.18 1.7 0 3.05 1.33 3.05 3.05 0 2.15-1.9 3.85-4.85 6.53l-.85.77z"
        fill="var(--accent)"
      />
      <path
        d="M62 18.5l-.5-.45C59.8 16.5 58.7 15.5 58.7 14.25c0-1 .8-1.8 1.8-1.8.57 0 1.12.27 1.5.7.38-.43.93-.7 1.5-.7 1 0 1.8.8 1.8 1.8 0 1.25-1.1 2.25-2.8 3.8l-.5.45z"
        fill="var(--accent)"
        fillOpacity="0.6"
      />
      <path
        d="M39 13.5l-.38-.35C37.3 12 36.5 11.2 36.5 10.25c0-.76.6-1.35 1.35-1.35.43 0 .85.2 1.15.53.3-.33.72-.53 1.15-.53.75 0 1.35.59 1.35 1.35 0 .95-.8 1.75-2.12 2.9l-.38.35z"
        stroke="var(--accent)"
        strokeOpacity="0.45"
        strokeWidth="1.2"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function MoodIcon({ label, size = 16 }: { label: string; size?: number }) {
  const key = moodIconKeyFor(label);
  const props = { size, strokeWidth: 1.6, "aria-hidden": true as const };
  switch (key) {
    case "WORK":
      return <Laptop {...props} />;
    case "MEAL":
      return <Utensils {...props} />;
    case "FREE_CALL":
      return <Phone {...props} />;
    case "SLEEP":
      return <Moon {...props} />;
    case "HUG":
      return <Sparkles {...props} />;
    case "MISS_YOU":
    default:
      return <Heart {...props} />;
  }
}
