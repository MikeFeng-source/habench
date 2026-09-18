/*
 * Copyright 2026 habench Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.habench.control.experiment;

/**
 * Sysbench OLTP mix weights (sum need not be 100; normalized at runtime).
 */
public class SysbenchMixConfig {
  private int pointSelect = 10;
  private int simpleRange = 15;
  private int sumRange = 5;
  private int orderRange = 5;
  private int distinctRange = 5;
  private int indexUpdate = 15;
  private int nonIndexUpdate = 15;
  private int delete = 15;
  private int insert = 15;

  public int getPointSelect() {
    return pointSelect;
  }

  public void setPointSelect(int pointSelect) {
    this.pointSelect = pointSelect;
  }

  public int getSimpleRange() {
    return simpleRange;
  }

  public void setSimpleRange(int simpleRange) {
    this.simpleRange = simpleRange;
  }

  public int getSumRange() {
    return sumRange;
  }

  public void setSumRange(int sumRange) {
    this.sumRange = sumRange;
  }

  public int getOrderRange() {
    return orderRange;
  }

  public void setOrderRange(int orderRange) {
    this.orderRange = orderRange;
  }

  public int getDistinctRange() {
    return distinctRange;
  }

  public void setDistinctRange(int distinctRange) {
    this.distinctRange = distinctRange;
  }

  public int getIndexUpdate() {
    return indexUpdate;
  }

  public void setIndexUpdate(int indexUpdate) {
    this.indexUpdate = indexUpdate;
  }

  public int getNonIndexUpdate() {
    return nonIndexUpdate;
  }

  public void setNonIndexUpdate(int nonIndexUpdate) {
    this.nonIndexUpdate = nonIndexUpdate;
  }

  public int getDelete() {
    return delete;
  }

  public void setDelete(int delete) {
    this.delete = delete;
  }

  public int getInsert() {
    return insert;
  }

  public void setInsert(int insert) {
    this.insert = insert;
  }
}
