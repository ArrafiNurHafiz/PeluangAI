from main import app
from profiles import router as profiles_router
from requests_api import router as requests_router
from planning import router as planning_router
from agent_api import router as agent_router

app.include_router(profiles_router)
app.include_router(requests_router)
app.include_router(planning_router)
app.include_router(agent_router)
