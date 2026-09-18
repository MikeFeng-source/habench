import React, { ReactNode } from "react";

interface MetricTooltipCardProps {
  label: string;
  value: ReactNode;
  short: string;
  detail: string;
  className?: string;
  as?: "div" | "button";
  onClick?: () => void;
}

/** Metric card with short subtitle; full spec shown on hover tooltip. */
export default function MetricTooltipCard({
  label,
  value,
  short,
  detail,
  className = "",
  as = "div",
  onClick,
}: MetricTooltipCardProps) {
  const Tag = as;
  return (
    <Tag
      type={as === "button" ? "button" : undefined}
      className={`card card--metric-tooltip ${className}`.trim()}
      onClick={onClick}
    >
      <div className="label">{label}</div>
      <div className="value">{value}</div>
      <div className="sub">{short}</div>
      <div className="card-tooltip" role="tooltip">
        {detail}
      </div>
    </Tag>
  );
}
