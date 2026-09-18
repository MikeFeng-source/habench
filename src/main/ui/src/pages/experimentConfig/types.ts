import { ExperimentStartRequest } from "../../api";

export type ExperimentForm = ExperimentStartRequest["experiment"];
export type ExperimentUpdate = (patch: Partial<ExperimentForm>) => void;
export type ConnectionForm = ExperimentForm["connections"][number];

export function deepClone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T;
}
