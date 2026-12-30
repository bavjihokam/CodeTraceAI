package com.codetrace.ai.data

import com.codetrace.ai.model.ProgrammingLanguage
import com.codetrace.ai.model.ProjectFile

object SampleProjects {

    fun sampleCodeFor(language: ProgrammingLanguage): String = when (language) {
        ProgrammingLanguage.JAVASCRIPT -> """
            function calculateDiscount(prices, taxRate) {
              let subtotal = 0;
              for (let i = 0; i < prices.length; i++) {
                subtotal = subtotal + prices[i];
              }
              let tax = subtotal * taxRate;
              let total = subtotal + tax;
              console.log("Total payable:", total);
              return total;
            }

            let cart = [100, 250, 150];
            let finalBill = calculateDiscount(cart, 0.1);
            console.log("Done:", finalBill);
        """.trimIndent()

        ProgrammingLanguage.NEXTJS -> """
            // app/actions/order.js (Next.js Server Action)
            export async function createOrder(items) {
              let amount = 0;
              for (let i = 0; i < items.length; i++) {
                amount = amount + items[i];
              }
              let status = amount >= 500 ? "FREE_DELIVERY" : "STANDARD";
              console.log("Order status:", status);
              return { amount, status };
            }

            let result = createOrder([200, 350]);
            console.log("Response:", result);
        """.trimIndent()

        ProgrammingLanguage.PYTHON -> """
            def count_passed(scores, passing_mark):
                passed = 0
                total = 0
                for score in scores:
                    total = total + score
                    if score >= passing_mark:
                        passed = passed + 1
                avg = total / len(scores)
                print("Passed:", passed)
                print("Average:", avg)
                return passed

            marks = [45, 72, 88, 30, 64]
            result = count_passed(marks, 50)
            print("Result:", result)
        """.trimIndent()

        ProgrammingLanguage.KOTLIN -> """
            fun calculateBonus(salary: Int, rating: Int): Int {
                var bonus = 0
                if (rating >= 4) {
                    bonus = salary * 20 / 100
                } else {
                    bonus = salary * 5 / 100
                }
                val total = salary + bonus
                println("Total Payout: " + total)
                return total
            }

            fun main() {
                val finalPay = calculateBonus(50000, 5)
                println("Done: " + finalPay)
            }
        """.trimIndent()

        ProgrammingLanguage.JAVA -> """
            public class Main {
                static int sumEvens(int n) {
                    int sum = 0;
                    for (int i = 1; i <= n; i++) {
                        if (i % 2 == 0) {
                            sum = sum + i;
                        }
                    }
                    System.out.println("Even Sum: " + sum);
                    return sum;
                }

                public static void main(String[] args) {
                    int ans = sumEvens(6);
                    System.out.println("Final: " + ans);
                }
            }
        """.trimIndent()

        ProgrammingLanguage.CPP -> """
            #include <iostream>
            using namespace std;

            int factorial(int n) {
                int result = 1;
                for (int i = 1; i <= n; i++) {
                    result = result * i;
                }
                cout << "Factorial: " << result << endl;
                return result;
            }

            int main() {
                int ans = factorial(4);
                cout << "Output: " << ans << endl;
                return 0;
            }
        """.trimIndent()
    }

    fun demoNextJsProject(): List<ProjectFile> = listOf(
        ProjectFile(
            path = "app/page.jsx",
            name = "page.jsx",
            language = ProgrammingLanguage.NEXTJS,
            content = """
                import { CartPanel } from "../components/CartPanel.jsx";
                import { getCartTotal } from "../lib/pricing.js";

                export default function CheckoutPage() {
                  const initialItems = [199, 349, 152];
                  const initialTotal = getCartTotal(initialItems);
                  console.log("Page rendered with total:", initialTotal);
                  return CartPanel(initialItems, initialTotal);
                }
            """.trimIndent()
        ),
        ProjectFile(
            path = "components/CartPanel.jsx",
            name = "CartPanel.jsx",
            language = ProgrammingLanguage.NEXTJS,
            content = """
                "use client";
                import { applyCouponCode } from "../lib/pricing.js";
                import { createOrder } from "../app/actions/order.js";

                export function CartPanel(items, total) {
                  let payable = total;

                  function handleApplyCoupon() {
                    payable = applyCouponCode(payable, "SAVE100");
                    console.log("Coupon applied, new payable:", payable);
                    return payable;
                  }

                  async function handlePlaceOrder() {
                    const order = await createOrder("user_42", payable);
                    console.log("UI updated -> Order Confirmed:", order);
                    return order;
                  }

                  // UI Buttons: onClick={handleApplyCoupon} | onClick={handlePlaceOrder}
                  return { payable, handleApplyCoupon, handlePlaceOrder };
                }
            """.trimIndent()
        ),
        ProjectFile(
            path = "lib/pricing.js",
            name = "pricing.js",
            language = ProgrammingLanguage.JAVASCRIPT,
            content = """
                export function getCartTotal(prices) {
                  let sum = 0;
                  for (let i = 0; i < prices.length; i++) {
                    sum = sum + prices[i];
                  }
                  const discount = sum >= 500 ? 50 : 0;
                  const finalPrice = sum - discount;
                  console.log("Calculated price:", finalPrice);
                  return finalPrice;
                }

                export function applyCouponCode(amount, code) {
                  const off = code == "SAVE100" ? 100 : 0;
                  const updated = amount - off;
                  console.log("Coupon discount:", off);
                  return updated;
                }
            """.trimIndent()
        ),
        ProjectFile(
            path = "app/actions/order.js",
            name = "order.js",
            language = ProgrammingLanguage.NEXTJS,
            content = """
                "use server";
                import { saveOrderToDb } from "../../lib/db.js";

                export async function createOrder(userId, amount) {
                  const orderId = "ORD-" + amount;
                  const saved = saveOrderToDb(orderId, userId, amount);
                  console.log("Server Action finished:", saved);
                  return saved;
                }
            """.trimIndent()
        ),
        ProjectFile(
            path = "lib/db.js",
            name = "db.js",
            language = ProgrammingLanguage.JAVASCRIPT,
            content = """
                export function saveOrderToDb(orderId, userId, amount) {
                  const record = { orderId, userId, amount, status: "CONFIRMED" };
                  console.log("DB Inserted:", orderId);
                  return record;
                }
            """.trimIndent()
        )
    )
}
