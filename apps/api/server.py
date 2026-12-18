from agent_api import router as agent_router
from extraction import router as extraction_router
from main import app
from planning import router as planning_router
from profiles import router as profiles_router
from requests_api import router as requests_router

app.include_router(profiles_router)
app.include_router(requests_router)
app.include_router(planning_router)
app.include_router(agent_router)
app.include_router(extraction_router)
