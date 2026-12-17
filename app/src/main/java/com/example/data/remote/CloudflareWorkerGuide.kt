package com.example.data.remote

object CloudflareWorkerGuide {
    val bengaliSteps: List<Pair<String, String>> = listOf(
        "ধাপ ১: Cloudflare ড্যাশবোর্ড খুলুন" to
            "dash.cloudflare.com-এ লগইন করে Workers & Pages → Create → Create Worker অপশনে যান এবং নতুন একটি Worker তৈরি করুন।",
        "ধাপ ২: Workers AI Binding যোগ করুন" to
            "Worker-এর Settings → Bindings → Add → Workers AI নির্বাচন করে Variable name দিন `AI`। চাইলে নিরাপত্তা বাড়াতে একটি `PROXY_SECRET` Environment Variable যোগ করুন।",
        "ধাপ ৩: নিচের কোডটি Deploy করুন" to
            "Worker-এর Edit Code এডিটরে গিয়ে নিচের JavaScript কোডটি পেস্ট করে Deploy বাটনে ক্লিক করুন।",
        "ধাপ ৪: মায়াবতী AI Settings-এ Worker URL বসান" to
            "প্রাপ্ত `https://<your-worker>.workers.dev` URL (এবং ঐচ্ছিক Worker Token) এখানে Cloudflare Worker URL ফিল্ডে দিয়ে Test চাপুন।"
    )

    val workerJsTemplate: String = """
        export default {
          async fetch(request, env) {
            if (request.method === "OPTIONS") {
              return new Response(null, {
                headers: {
                  "Access-Control-Allow-Origin": "*",
                  "Access-Control-Allow-Headers": "Content-Type, Authorization",
                  "Access-Control-Allow-Methods": "POST, OPTIONS"
                }
              });
            }
            if (request.method !== "POST") {
              return new Response("MAYABOTI AI Cloudflare Worker Ready", { status: 200 });
            }
            if (env.PROXY_SECRET) {
              const auth = request.headers.get("Authorization") || "";
              if (auth !== `Bearer ${'$'}{env.PROXY_SECRET}`) {
                return Response.json({ success: false, error: "Unauthorized Worker Token" }, { status: 401 });
              }
            }
            const body = await request.json();
            const model = body.model || "@cf/meta/llama-3.3-70b-instruct-fp8-fast";
            if (body.prompt && model.includes("flux")) {
              const imageResult = await env.AI.run(model, {
                prompt: body.prompt,
                num_steps: body.num_steps || 4
              });
              return Response.json({ success: true, result: imageResult });
            }
            const aiResult = await env.AI.run(model, {
              messages: body.messages || [{ role: "user", content: body.prompt || "Hello" }],
              stream: Boolean(body.stream),
              max_tokens: body.max_tokens || 1024
            });
            if (body.stream) {
              return new Response(aiResult, {
                headers: { "Content-Type": "text/event-stream" }
              });
            }
            return Response.json({ success: true, result: aiResult });
          }
        };
    """.trimIndent()
}
