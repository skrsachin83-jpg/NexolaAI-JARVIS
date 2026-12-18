/**
 * SANDAR COLLECTION business API bridge for Friday.
 * Every write is owner-authenticated and explicitly confirmed.
 * Upstream SANDAR API key remains a Worker secret.
 */
const HEADERS = { "content-type":"application/json; charset=utf-8", "cache-control":"no-store", "x-content-type-options":"nosniff" };
const READ = new Set(["ping","products","product","categories","orders","order"]);
const WRITE = new Set(["stock","product","products","order_status","delete"]);
function json(data,status=200,cors={}) { return new Response(JSON.stringify(data),{status,headers:{...HEADERS,...cors}}); }
function fail(message,status=400,cors={}) { return json({ok:false,error:message},status,cors); }
function validId(value) { return /^\d{1,10}$/.test(String(value ?? "")); }
function validSku(value) { return /^[A-Za-z0-9_-]{1,80}$/.test(String(value ?? "")); }
function cleanQuery(source,allowed) { const out=new URLSearchParams(); for(const key of allowed){const value=source.get(key);if(value!==null&&value!=="")out.set(key,value.slice(0,160));} return out; }

function validateProduct(product) {
  if(!product||typeof product!=="object"||Array.isArray(product)) return "Each product must be a JSON object.";
  if(typeof product.name!=="string"||!product.name.trim()) return "Product name is required.";
  if(!Number.isFinite(Number(product.price))||Number(product.price)<=0) return "A valid positive product price is required.";
  if(product.stock!==undefined&&(!Number.isInteger(product.stock)||product.stock<0)) return "Stock must be a non-negative integer.";
  for(const key of ["meta_title","seo_title","meta_description","seo_description","short_description","description","category","sub_category","size","color","badge","sku"]) {
    if(product[key]!==undefined && typeof product[key]!=="string" && !Array.isArray(product[key])) return key+" must be text.";
  }
  return null;
}

export async function handleFridayBusinessRequest(request,env,authorizeUser,cors={}) {
  const reject=(message,status=400)=>fail(message,status,cors);
  const respond=(data,status=200)=>json(data,status,cors);
  if(typeof authorizeUser!=="function")return reject("Business authorization is not configured.",503);
  let authorized=false;
  try{authorized=await authorizeUser(request,env);}catch{return reject("Business authorization failed.",401);}
  if(!authorized)return reject("Unauthorized.",401);
  if(!env.SANDAR_API_BASE||!env.SANDAR_API_KEY)return reject("SANDAR API secrets are not configured.",503);

  const incoming=new URL(request.url);
  const route=incoming.pathname.startsWith("/business/v1/")?incoming.pathname.slice("/business/v1/".length).split("/")[0]:"";
  const method=request.method.toUpperCase();
  if(!READ.has(route)&&!WRITE.has(route))return reject("Unsupported business action.",404);
  if(method==="GET"&&!READ.has(route))return reject("Method not allowed.",405);
  if(method!=="GET"&&!WRITE.has(route))return reject("Method not allowed.",405);
  if(method!=="GET"&&method!=="POST")return reject("Use POST for business changes.",405);

  const upstream=new URL(env.SANDAR_API_BASE);
  upstream.searchParams.set("r",route);
  let body;
  if(method==="GET"){
    const allowed=route==="products"?["page","per","q","category","stock","visible"]:
      route==="product"||route==="order"?["id","sku"]:
      route==="orders"?["page","per","status","pay","country","from","to","items"]:[];
    const query=cleanQuery(incoming.searchParams,allowed);
    for(const [key,value] of query)upstream.searchParams.set(key,value);
    if((route==="product"||route==="order")&&!validId(incoming.searchParams.get("id"))&&
      !(route==="product"&&validSku(incoming.searchParams.get("sku")))) return reject("A valid product id/SKU or order id is required.");
  } else {
    if(!(request.headers.get("content-type")||"").toLowerCase().includes("application/json"))return reject("Send JSON content.",415);
    let input;
    try{const raw=await request.text();if(raw.length>32768)return reject("Request body is too large.",413);input=JSON.parse(raw);}
    catch{return reject("Invalid JSON body.");}
    if(!input||typeof input!=="object"||Array.isArray(input))return reject("JSON object required.");
    if(input.confirmed!==true)return reject("Confirmation required before changing the store.",409);
    delete input.confirmed;

    if(route==="stock"){
      if((!validId(input.id)&&!validSku(input.sku))||
        (!(Number.isInteger(input.stock)&&input.stock>=0)&&!Number.isInteger(input.delta))) {
        return reject("Stock update needs a product id/SKU and non-negative stock or integer delta.");
      }
    } else if(route==="order_status"){
      const nextStatus=typeof input.order_status==="string"?input.order_status:input.status;
      if(!validId(input.id)||!["new","confirmed","shipped","delivered","cancelled"].includes(nextStatus))return reject("Invalid order status update.");
      input.order_status=nextStatus;
      delete input.status;
    } else if(route==="product"){
      const problem=validateProduct(input);
      if(problem)return reject(problem);
      if(input.id!==undefined&&!validId(input.id))return reject("Invalid product id.");
      if(input.sku!==undefined&&!validSku(input.sku))return reject("Invalid product SKU.");
    } else if(route==="products"){
      const products=Array.isArray(input.products)?input.products:(Array.isArray(input)?input:null);
      if(!products||products.length<1||products.length>50)return reject("Send 1 to 50 products.");
      for(let i=0;i<products.length;i++){const problem=validateProduct(products[i]);if(problem)return reject("Product "+(i+1)+": "+problem);}
      input={products};
    } else if(route==="delete"){
      if(!validId(input.id)&&!validSku(input.sku))return reject("Delete needs an exact product id or SKU.");
      // Safe website removal only: hide/archive. Permanent deletion is intentionally not exposed.
      input.hard=false;
    }
    body=JSON.stringify(input);
  }

  let response;
  try{
    // SANDAR api.php defines business writes as POST routes (including order_status and delete).
    response=await fetch(upstream,{
      method:method==="GET"?"GET":"POST",
      headers:{"x-api-key":env.SANDAR_API_KEY,...(body?{"content-type":"application/json"}:{}),accept:"application/json"},
      body,signal:AbortSignal.timeout(12000)
    });
  }catch{return reject("SANDAR website API is unreachable.",502);}
  let data;
  try{data=await response.json();}catch{return reject("SANDAR API returned an invalid response.",502);}
  if(!response.ok)return respond({ok:false,error:typeof data.error==="string"?data.error.slice(0,240):"SANDAR API request failed."},response.status);
  return respond(data,response.status);
}
