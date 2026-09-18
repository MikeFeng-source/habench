import React, { ReactNode } from "react";

interface VisualizationProps {
  title: string;
  subtitle?: string;
  tooltip?: string;
  children: ReactNode;
}

export default function Visualization({ title, subtitle, tooltip, children }: VisualizationProps) {
  return (
    <div className="visualization">
      <div className="visualization__header">
        <span className="visualization__title">{title}</span>
        {subtitle && <span className="visualization__subtitle">{subtitle}</span>}
        {tooltip && (
          <div className="visualization__tooltip">
            <span className="visualization__info" title={tooltip}>i</span>
          </div>
        )}
      </div>
      <div className="visualization__content">{children}</div>
    </div>
  );
}
